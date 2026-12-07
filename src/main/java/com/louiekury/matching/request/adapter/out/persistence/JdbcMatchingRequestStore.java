package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.IdempotencyConflictException;
import com.louiekury.matching.request.application.MatchingRequest;
import com.louiekury.matching.request.application.MatchingRequestInput;
import com.louiekury.matching.request.application.MatchingRequestStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMatchingRequestStore implements MatchingRequestStore {
    private final JdbcTemplate jdbc;
    public JdbcMatchingRequestStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public MatchingRequest createOrGet(MatchingRequestInput input) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO consultation_request (uuid, caregiver_uuid, pet_uuid, medical_subject_uuid,
                idempotency_key, channel, is_emergency, status, origin_lat, origin_lng,
                search_radius_m, symptom_memo, requested_at, expire_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'MATCHING', ?, ?, 500, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6) + INTERVAL 60 SECOND)
            ON DUPLICATE KEY UPDATE id = id
            """, id.toString(), input.caregiverId().toString(), input.petId().toString(), input.medicalSubjectId().toString(),
            input.idempotencyKey(), input.channel(), input.emergency(), input.latitude(), input.longitude(), input.symptom());
        List<MatchingRequest> rows = jdbc.query("SELECT * FROM consultation_request WHERE caregiver_uuid = ? AND idempotency_key = ? FOR UPDATE",
            (rs, n) -> map(rs), input.caregiverId().toString(), input.idempotencyKey());
        if (rows.size() != 1) throw new IllegalStateException("Unable to create request");
        MatchingRequest saved = rows.get(0);
        if (saved.id().equals(id)) {
            for (UUID mediaId : input.mediaIds()) jdbc.update("INSERT INTO request_media (request_id, media_uuid) SELECT id, ? FROM consultation_request WHERE uuid = ?", mediaId.toString(), id.toString());
            return find(input.caregiverId(), id).orElseThrow();
        }
        if (!sameInput(saved, input)) throw new IdempotencyConflictException();
        return saved;
    }

    private boolean sameInput(MatchingRequest a, MatchingRequestInput b) {
        return a.petId().equals(b.petId()) && a.medicalSubjectId().equals(b.medicalSubjectId())
            && a.channel().equals(b.channel()) && a.emergency() == b.emergency()
            && a.latitude().compareTo(b.latitude()) == 0 && a.longitude().compareTo(b.longitude()) == 0
            && Objects.equals(a.symptom(), b.symptom())
            && a.mediaIds().stream().sorted().toList().equals(b.mediaIds().stream().sorted().toList());
    }

    @Override
    public Optional<MatchingRequest> find(UUID caregiverId, UUID requestId) {
        return jdbc.query("SELECT * FROM consultation_request WHERE caregiver_uuid = ? AND uuid = ?",
            (rs, n) -> map(rs), caregiverId.toString(), requestId.toString()).stream().findFirst();
    }

    private MatchingRequest map(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        List<UUID> media = jdbc.query("SELECT media_uuid FROM request_media WHERE request_id = ? ORDER BY media_uuid",
            (row, n) -> UUID.fromString(row.getString(1)), id);
        return new MatchingRequest(UUID.fromString(rs.getString("uuid")), UUID.fromString(rs.getString("caregiver_uuid")),
            UUID.fromString(rs.getString("pet_uuid")), UUID.fromString(rs.getString("medical_subject_uuid")),
            rs.getString("idempotency_key"), rs.getString("channel"), rs.getBoolean("is_emergency"),
            rs.getBigDecimal("origin_lat"), rs.getBigDecimal("origin_lng"), rs.getString("symptom_memo"), media,
            rs.getString("status"), rs.getTimestamp("requested_at").toLocalDateTime().toInstant(java.time.ZoneOffset.UTC),
            rs.getTimestamp("expire_at").toLocalDateTime().toInstant(java.time.ZoneOffset.UTC),
            nullableUuid(rs.getString("assigned_vet_uuid")), nullableUuid(rs.getString("assigned_hospital_uuid")));
    }

    private UUID nullableUuid(String value) { return value == null ? null : UUID.fromString(value); }

    @Override
    public boolean cancel(UUID caregiverId, UUID requestId) {
        if (jdbc.query("SELECT id FROM consultation_request WHERE uuid = ? AND caregiver_uuid = ? FOR UPDATE",
            (rs, n) -> rs.getLong(1), requestId.toString(), caregiverId.toString()).isEmpty()) return false;
        return jdbc.update("UPDATE consultation_request SET status = 'CANCELLED' WHERE uuid = ? AND caregiver_uuid = ? AND status = 'MATCHING' AND expire_at > UTC_TIMESTAMP(6)", requestId.toString(), caregiverId.toString()) == 1;
    }

    @Override
    public boolean expire(UUID requestId) {
        return jdbc.update("UPDATE consultation_request SET status = 'EXPIRED' WHERE uuid = ? AND status = 'MATCHING' AND expire_at <= UTC_TIMESTAMP(6)", requestId.toString()) == 1;
    }

    @Override
    public boolean assign(UUID requestId, UUID veterinarianId, UUID hospitalId) {
        if (jdbc.query("SELECT id FROM consultation_request WHERE uuid = ? FOR UPDATE",
            (rs, n) -> rs.getLong(1), requestId.toString()).isEmpty()) return false;
        return jdbc.update("UPDATE consultation_request SET status = 'MATCHED', assigned_vet_uuid = ?, assigned_hospital_uuid = ?, assigned_at = UTC_TIMESTAMP(6) WHERE uuid = ? AND status = 'MATCHING' AND expire_at > UTC_TIMESTAMP(6)", veterinarianId.toString(), hospitalId.toString(), requestId.toString()) == 1;
    }
}
