package com.louiekury.matching.connection.application;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ConsultationRequestVerifier verifier;
    private final JdbcTemplate jdbc;
    private final ChatMessageStore messages;

    @Transactional
    public ChatMessage send(String authorization, String requestId, String key, String text) {
        UUID account = verifier.authenticate(authorization);
        if (key == null || key.isBlank() || key.length() > 128 || !key.matches("[\\x21-\\x7E]+")
            || text == null || text.isBlank() || text.length() > 4000) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        return messages.send(room(account, requestId, true), account.toString(), key, text);
    }

    public List<ChatMessage> recent(String authorization, String requestId, long after) {
        UUID account = verifier.authenticate(authorization);
        if (after < 0) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        return messages.recent(room(account, requestId, false), after);
    }

    private String room(UUID accountId, String requestId, boolean lock) {
        UUID id;
        try {
            id = UUID.fromString(requestId);
            if (!id.toString().equalsIgnoreCase(requestId)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        String account = accountId.toString();
        List<String> rooms;
        try {
            rooms = jdbc.query("""
            SELECT r.uuid FROM consultation_request q
            JOIN svc_care.consultation c ON c.request_uuid = q.uuid
            JOIN svc_care.chat_room r ON r.consultation_id = c.id
            WHERE q.uuid = ? AND q.status = 'MATCHED' AND q.channel = 'CHAT'
              AND c.caregiver_uuid = q.caregiver_uuid AND c.vet_uuid = q.assigned_vet_uuid
              AND c.pet_uuid = q.pet_uuid AND c.hospital_uuid = q.assigned_hospital_uuid
              AND c.status IN ('READY', 'IN_PROGRESS') AND c.consult_type = 'CHAT'
              AND (q.caregiver_uuid = ? OR EXISTS
                (SELECT 1 FROM svc_clinic.veterinarian v WHERE v.uuid = q.assigned_vet_uuid AND v.account_uuid = ?))
            """ + (lock ? " AND r.status = 'READY' FOR UPDATE" : " AND r.status IN ('READY', 'CLOSED')"),
                (rs, n) -> rs.getString(1), id.toString(), account, account);
        } catch (DataAccessException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, exception);
        }
        if (rooms.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        return rooms.get(0);
    }
}
