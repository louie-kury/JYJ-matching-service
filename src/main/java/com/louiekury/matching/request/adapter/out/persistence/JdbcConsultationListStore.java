package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.port.in.dto.ConsultationListItem;
import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;
import com.louiekury.matching.request.application.port.out.ConsultationListStore;
import java.sql.Timestamp;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JdbcConsultationListStore implements ConsultationListStore {

    private final JdbcTemplate jdbc;

    @Override
    public ConsultationListPage find(UUID caregiverId, UUID petId, String status, int page, int size) {

        Timestamp now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)", Timestamp.class);

        String effectiveStatus = "CASE WHEN status = 'MATCHING' AND expire_at <= ? THEN 'EXPIRED' ELSE status END";

        StringBuilder where = new StringBuilder(" WHERE caregiver_uuid = ?");
        List<Object> filters = new ArrayList<>();

        filters.add(caregiverId.toString());

        if (petId != null) {
            where.append(" AND pet_uuid = ?");
            filters.add(petId.toString());
        }

        if (status != null) {
            where.append(" AND ").append(effectiveStatus).append(" = ?");
            filters.add(now);
            filters.add(status);
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request" + where, Long.class, filters.toArray());

        List<Object> arguments = new ArrayList<>();

        arguments.add(now);
        arguments.addAll(filters);
        arguments.add(size);

        arguments.add((long) page * size);

        List<ConsultationListItem> content = jdbc.query("SELECT uuid, pet_uuid, pet_name_snapshot, " + effectiveStatus
            + " AS effective_status, channel, requested_at, assigned_vet_uuid, assigned_hospital_uuid"
            + " FROM consultation_request" + where + " ORDER BY requested_at DESC, uuid DESC LIMIT ? OFFSET ?",
            (rs, n) -> new ConsultationListItem(UUID.fromString(rs.getString("uuid")),
                UUID.fromString(rs.getString("pet_uuid")), rs.getString("pet_name_snapshot"),
                rs.getString("pet_name_snapshot") == null ? "UNAVAILABLE" : "AVAILABLE", rs.getString("effective_status"),
                rs.getString("channel"), rs.getTimestamp("requested_at").toLocalDateTime().toInstant(ZoneOffset.UTC),
                nullableUuid(rs.getString("assigned_vet_uuid")), nullableUuid(rs.getString("assigned_hospital_uuid"))),
            arguments.toArray());

        return new ConsultationListPage(content, page, size, total == null ? 0 : total);
    }

    private static UUID nullableUuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }
}
