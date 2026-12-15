package com.louiekury.matching.connection.adapter.out;

import com.louiekury.matching.connection.application.ConnectionRoom;
import com.louiekury.matching.connection.application.ConnectionStore;
import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class JdbcConnectionStore implements ConnectionStore {

    private final JdbcTemplate jdbc;

    @Override
    public void ensureChatOpen(UUID accountId, UUID requestId, ConnectionRoom room) {
        String account = accountId.toString();
        var rooms = jdbc.query("""
            SELECT r.uuid FROM consultation_request q
            JOIN svc_care.consultation c ON c.request_uuid = q.uuid
            JOIN svc_care.chat_room r ON r.consultation_id = c.id
            WHERE q.uuid = ? AND q.status = 'MATCHED' AND q.channel = 'CHAT'
              AND c.uuid = ? AND r.uuid = ? AND r.status = 'READY'
              AND c.status IN ('READY', 'IN_PROGRESS') AND c.consult_type = 'CHAT'
              AND c.caregiver_uuid = q.caregiver_uuid AND c.pet_uuid = q.pet_uuid
              AND c.vet_uuid = q.assigned_vet_uuid AND c.hospital_uuid = q.assigned_hospital_uuid
              AND (q.caregiver_uuid = ? OR EXISTS
                (SELECT 1 FROM svc_clinic.veterinarian v WHERE v.uuid = q.assigned_vet_uuid AND v.account_uuid = ?))
            """, (rs, n) -> rs.getString(1), requestId.toString(), room.getConsultationId(), room.getRoomName(), account, account);
        if (rooms.size() != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
    }

    @Override
    @Transactional
    public ConnectionRoom createOrGet(UUID accountId, UUID requestId, String key) {
        String account = accountId.toString();
        String request = requestId.toString();
        var rows = jdbc.query("SELECT caregiver_uuid, pet_uuid, medical_subject_uuid, channel, is_emergency, status, assigned_vet_uuid, assigned_hospital_uuid FROM consultation_request WHERE uuid = ? FOR UPDATE",
            (rs, n) -> new RequestData(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getBoolean(5), rs.getString(6), rs.getString(7), rs.getString(8)), request);
        if (rows.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        RequestData data = rows.get(0);
        boolean isVeterinarian = !account.equals(data.caregiver) && data.vet != null && !jdbc.query(
            "SELECT uuid FROM svc_clinic.veterinarian WHERE uuid = ? AND account_uuid = ?",
            (rs, n) -> rs.getString(1), data.vet, account).isEmpty();
        if (!account.equals(data.caregiver) && !isVeterinarian) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (!"MATCHED".equals(data.status) || data.vet == null || data.hospital == null) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        if (!"VIDEO".equals(data.channel) && !"CHAT".equals(data.channel)) throw new BusinessException(ErrorCode.STATE_CONFLICT);

        jdbc.update("INSERT INTO connection_idempotency (account_uuid, idempotency_key, request_uuid) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE account_uuid = account_uuid", account, key, request);
        var keys = jdbc.query("SELECT request_uuid FROM connection_idempotency WHERE account_uuid = ? AND idempotency_key = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), account, key);
        if (keys.size() != 1 || !request.equals(keys.get(0))) throw new IdempotencyConflictException();

        var subjects = jdbc.query("SELECT id FROM svc_care.medical_subject WHERE uuid = ?", (rs, n) -> rs.getLong(1), data.subject);
        if (subjects.size() != 1) throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        var consults = jdbc.query("SELECT id, uuid, caregiver_uuid, pet_uuid, vet_uuid, hospital_uuid, consult_type, status, medical_subject_id, is_emergency FROM svc_care.consultation WHERE request_uuid = ? FOR UPDATE",
            (rs, n) -> new ConsultationData(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getLong(9), rs.getBoolean(10)), request);
        if (consults.size() > 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        if (consults.isEmpty()) {
            jdbc.update("INSERT INTO svc_care.consultation (uuid, request_uuid, caregiver_uuid, pet_uuid, vet_uuid, hospital_uuid, medical_subject_id, status, consult_type, is_emergency, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'READY', ?, ?, UTC_TIMESTAMP(6))",
                UUID.randomUUID().toString(), request, data.caregiver, data.pet, data.vet, data.hospital, subjects.get(0), data.channel, data.emergency);
            consults = jdbc.query("SELECT id, uuid, caregiver_uuid, pet_uuid, vet_uuid, hospital_uuid, consult_type, status, medical_subject_id, is_emergency FROM svc_care.consultation WHERE request_uuid = ? FOR UPDATE",
                (rs, n) -> new ConsultationData(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getLong(9), rs.getBoolean(10)), request);
        }
        if (consults.size() != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        ConsultationData c = consults.get(0);
        if (!data.caregiver.equals(c.caregiver) || !data.pet.equals(c.pet) || !data.vet.equals(c.vet)
            || !data.hospital.equals(c.hospital) || !data.channel.equals(c.type)
            || !("READY".equals(c.status) || "IN_PROGRESS".equals(c.status))
            || c.subjectId != subjects.get(0) || c.emergency != data.emergency) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        if ("CHAT".equals(data.channel)) {
            var rooms = jdbc.query("SELECT uuid, status FROM svc_care.chat_room WHERE consultation_id = ? FOR UPDATE",
                (rs, n) -> new SessionData(rs.getString(1), "CHAT", rs.getString(2), false), c.id);
            if (rooms.size() > 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            if (rooms.isEmpty()) {
                String room = UUID.randomUUID().toString();
                jdbc.update("INSERT INTO svc_care.chat_room (uuid, consultation_id, status, created_at) VALUES (?, ?, 'READY', UTC_TIMESTAMP(6))", room, c.id);
                return new ConnectionRoom(c.uuid, room, "CHAT");
            }
            if (!"READY".equals(rooms.get(0).status)) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            return new ConnectionRoom(c.uuid, rooms.get(0).room, "CHAT");
        }
        var sessions = jdbc.query("SELECT room_key, provider, status, ended_at FROM svc_care.video_session WHERE consultation_id = ? FOR UPDATE",
            (rs, n) -> new SessionData(rs.getString(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4) != null), c.id);
        if (sessions.size() > 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        if (sessions.isEmpty()) {
            String room = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO svc_care.video_session (uuid, consultation_id, provider, room_key, status) VALUES (?, ?, 'LIVEKIT', ?, 'READY')",
                UUID.randomUUID().toString(), c.id, room);
            return new ConnectionRoom(c.uuid, room, "VIDEO");
        }
        SessionData session = sessions.get(0);
        if (!"LIVEKIT".equals(session.provider) || session.ended
            || !("READY".equals(session.status) || ("LIVE".equals(session.status) && "IN_PROGRESS".equals(c.status)))
            || session.room == null || session.room.isBlank())
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        return new ConnectionRoom(c.uuid, session.room, "VIDEO");
    }

    private static class RequestData {

        final String caregiver, pet, subject, channel, status, vet, hospital;
        final boolean emergency;

        RequestData(String caregiver, String pet, String subject, String channel, boolean emergency, String status, String vet, String hospital) {
            this.caregiver = caregiver; this.pet = pet; this.subject = subject; this.channel = channel;
            this.emergency = emergency; this.status = status; this.vet = vet; this.hospital = hospital;
        }
    }
    private static class ConsultationData {

        final long id;
        final String uuid, caregiver, pet, vet, hospital, type, status;
        final long subjectId;
        final boolean emergency;

        ConsultationData(long id, String uuid, String caregiver, String pet, String vet, String hospital, String type, String status, long subjectId, boolean emergency) {
            this.id = id; this.uuid = uuid; this.caregiver = caregiver; this.pet = pet; this.vet = vet; this.hospital = hospital; this.type = type;
            this.status = status; this.subjectId = subjectId; this.emergency = emergency;
        }
    }
    private static class SessionData {

        final String room, provider, status;
        final boolean ended;

        SessionData(String room, String provider, String status, boolean ended) {
            this.room = room; this.provider = provider; this.status = status; this.ended = ended;
        }
    }
}
