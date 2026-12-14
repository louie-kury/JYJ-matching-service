package com.louiekury.matching.termination.adapter.out;

import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.termination.application.TerminationAcceptance;
import com.louiekury.matching.termination.application.TerminationStatus;
import com.louiekury.matching.termination.application.TerminationStore;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class JdbcTerminationStore implements TerminationStore {

    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public TerminationAcceptance terminate(UUID accountId, UUID consultationId, String key) {
        String account = accountId.toString();
        String consultation = consultationId.toString();
        jdbc.update("INSERT INTO termination_idempotency (account_uuid, idempotency_key, consultation_uuid, action_uuid) VALUES (?, ?, ?, NULL) ON DUPLICATE KEY UPDATE account_uuid = account_uuid", account, key, consultation);
        List<String> keys = jdbc.query("SELECT consultation_uuid FROM termination_idempotency WHERE account_uuid = ? AND idempotency_key = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), account, key);
        if (!keys.isEmpty() && !consultation.equals(keys.get(0))) throw new IdempotencyConflictException();
        Consultation c = lockedConsultation(consultation, account);

        List<Action> actions = jdbc.query("SELECT action_uuid, requested_at, finished_at FROM termination_action WHERE consultation_uuid = ? FOR UPDATE",
            (rs, n) -> new Action(rs.getString(1), instant(rs.getObject(2, LocalDateTime.class)), instant(rs.getObject(3, LocalDateTime.class))), consultation);
        Action action;
        if (actions.isEmpty()) {
            if (!"READY".equals(c.status) && !"IN_PROGRESS".equals(c.status)) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            // An unexpired LiveKit token may recreate a deleted room. Do not claim video termination.
            if ("VIDEO".equals(c.channel)) throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
            if (!"CHAT".equals(c.channel)) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            int closed = jdbc.update("UPDATE svc_care.chat_room SET status = 'CLOSED', closed_at = UTC_TIMESTAMP(6) WHERE consultation_id = ? AND status = 'READY'", c.id);
            if (closed != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            int released = jdbc.update("DELETE FROM active_vet_assignment WHERE vet_uuid = ? AND request_uuid = ?", c.vet, c.request);
            if (released != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
            String actionId = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO termination_action (action_uuid, consultation_uuid, requested_at, finished_at) VALUES (?, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", actionId, consultation);
            action = jdbc.queryForObject("SELECT action_uuid, requested_at, finished_at FROM termination_action WHERE action_uuid = ?",
                (rs, n) -> new Action(rs.getString(1), instant(rs.getObject(2, LocalDateTime.class)), instant(rs.getObject(3, LocalDateTime.class))), actionId);
        } else if (actions.size() == 1) {
            action = actions.get(0);
        } else {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        jdbc.update("UPDATE termination_idempotency SET action_uuid = ? WHERE account_uuid = ? AND idempotency_key = ?",
            action.id, account, key);
        List<String> bound = jdbc.query("SELECT consultation_uuid FROM termination_idempotency WHERE account_uuid = ? AND idempotency_key = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), account, key);
        if (bound.size() != 1 || !consultation.equals(bound.get(0))) throw new IdempotencyConflictException();
        return new TerminationAcceptance(action.id, consultation, "ACCEPTED", action.requestedAt);
    }

    @Override
    @Transactional(readOnly = true)
    public TerminationStatus status(UUID accountId, UUID consultationId, UUID actionId) {
        String account = accountId.toString();
        String consultation = consultationId.toString();
        List<TerminationStatus> results = jdbc.query("""
            SELECT a.action_uuid, a.consultation_uuid, a.requested_at, a.finished_at
              FROM termination_action a
              JOIN svc_care.consultation c ON c.uuid = a.consultation_uuid
              JOIN consultation_request q ON q.uuid = c.request_uuid
             WHERE a.action_uuid = ? AND a.consultation_uuid = ?
               AND c.caregiver_uuid = q.caregiver_uuid AND c.vet_uuid = q.assigned_vet_uuid
               AND (q.caregiver_uuid = ? OR EXISTS
                    (SELECT 1 FROM svc_clinic.veterinarian v WHERE v.uuid = q.assigned_vet_uuid AND v.account_uuid = ?))
            """, (rs, n) -> new TerminationStatus(rs.getString(1), rs.getString(2), "SUCCEEDED",
                instant(rs.getObject(3, LocalDateTime.class)), instant(rs.getObject(4, LocalDateTime.class)), null), actionId.toString(), consultation, account, account);
        if (results.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        return results.get(0);
    }

    private Consultation lockedConsultation(String consultation, String account) {
        List<String> requests = jdbc.query("SELECT request_uuid FROM svc_care.consultation WHERE uuid = ?",
            (rs, n) -> rs.getString(1), consultation);
        if (requests.size() != 1 || requests.get(0) == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        String request = requests.get(0);
        List<Request> requestRows = jdbc.query("SELECT caregiver_uuid, assigned_vet_uuid, assigned_hospital_uuid, channel, status FROM consultation_request WHERE uuid = ? FOR UPDATE",
            (rs, n) -> new Request(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), request);
        if (requestRows.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        Request q = requestRows.get(0);
        boolean vet = q.vet != null && !jdbc.query("SELECT uuid FROM svc_clinic.veterinarian WHERE uuid = ? AND account_uuid = ?",
            (rs, n) -> rs.getString(1), q.vet, account).isEmpty();
        if (!account.equals(q.caregiver) && !vet) throw new BusinessException(ErrorCode.NOT_FOUND);
        List<Consultation> rows = jdbc.query("SELECT id, caregiver_uuid, vet_uuid, hospital_uuid, consult_type, status FROM svc_care.consultation WHERE uuid = ? AND request_uuid = ? FOR UPDATE",
            (rs, n) -> new Consultation(rs.getLong(1), request, rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6)), consultation, request);
        if (rows.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        Consultation c = rows.get(0);
        if (!"MATCHED".equals(q.status) || q.vet == null || q.hospital == null || !q.caregiver.equals(c.caregiver)
            || !q.vet.equals(c.vet) || !q.hospital.equals(c.hospital) || !q.channel.equals(c.channel)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return c;
    }

    private static Instant instant(LocalDateTime value) { return value == null ? null : value.toInstant(ZoneOffset.UTC); }
    private record Request(String caregiver, String vet, String hospital, String channel, String status) {}
    private record Consultation(long id, String request, String caregiver, String vet, String hospital, String channel, String status) {}
    private record Action(String id, Instant requestedAt, Instant finishedAt) {}
}
