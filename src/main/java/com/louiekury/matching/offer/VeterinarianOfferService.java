package com.louiekury.matching.offer;

import com.louiekury.matching.offer.VeterinarianOfferController.AcceptanceResponse;
import com.louiekury.matching.offer.VeterinarianOfferController.OfferResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.AssignmentReleaseResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class VeterinarianOfferService {

    private final JdbcTemplate jdbc;

    private String veterinarian(UUID account) {
        return jdbc.query("SELECT uuid FROM svc_clinic.veterinarian WHERE account_uuid = ?",
            (rs, n) -> rs.getString(1), account.toString()).stream().findFirst()
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "수의사 정보를 찾을 수 없습니다."));
    }

    @Transactional(readOnly = true)
    public List<OfferResponse> list(UUID account) {
        String vet = veterinarian(account);
        return jdbc.query("""
            SELECT o.uuid, r.uuid, o.hospital_uuid, o.distance_m, r.channel, r.pet_name_snapshot, r.symptom_memo
              FROM match_offer o JOIN consultation_request r ON r.id = o.request_id
             WHERE o.vet_uuid = ? AND o.status = 'OFFERED' AND o.respond_by > UTC_TIMESTAMP(6)
               AND r.status = 'MATCHING' AND r.expire_at > UTC_TIMESTAMP(6)
               AND NOT EXISTS (SELECT 1 FROM active_vet_assignment a WHERE a.vet_uuid = o.vet_uuid)
             ORDER BY o.offered_at, o.distance_m, o.id
            """, (rs, n) -> new OfferResponse(UUID.fromString(rs.getString(1)), UUID.fromString(rs.getString(2)),
                UUID.fromString(rs.getString(3)), rs.getInt(4), rs.getString(5), rs.getString(6), rs.getString(7)), vet);
    }

    @Transactional
    public AcceptanceResponse accept(UUID account, UUID offerId) {
        String vet = veterinarian(account);
        var requests = jdbc.query("SELECT request_id FROM match_offer WHERE uuid = ? AND vet_uuid = ?",
            (rs, n) -> rs.getLong(1), offerId.toString(), vet);
        if (requests.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "매칭 제안을 찾을 수 없습니다.");
        long requestId = requests.get(0);
        var requestUuids = jdbc.query("SELECT uuid FROM consultation_request WHERE id = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), requestId);
        if (requestUuids.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "매칭 제안을 찾을 수 없습니다.");
        String requestUuid = requestUuids.get(0);
        var accepted = jdbc.query("SELECT status FROM match_offer WHERE uuid = ? AND vet_uuid = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), offerId.toString(), vet);
        if (accepted.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "매칭 제안을 찾을 수 없습니다.");
        if ("ACCEPTED".equals(accepted.get(0))) return new AcceptanceResponse(offerId, UUID.fromString(requestUuid), "MATCHED");
        RedisAcceptGate.Outcome gate = RedisAcceptGate.claim(requestUuid, vet);
        if (gate == RedisAcceptGate.Outcome.REJECTED) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        if (gate != RedisAcceptGate.Outcome.SKIPPED && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != TransactionSynchronization.STATUS_COMMITTED) {
                        RedisAcceptGate.release(requestUuid, vet);
                    }
                }
            });
        }

        List<Integer> valid = jdbc.query("""
            SELECT 1 FROM match_offer o
            JOIN consultation_request r ON r.id = o.request_id
            JOIN svc_clinic.veterinarian v ON v.uuid = o.vet_uuid AND v.account_uuid = ? AND v.is_available = 1
            JOIN svc_clinic.vet_duty_session d ON d.vet_id = v.id AND d.ended_at IS NULL
            JOIN svc_clinic.hospital h ON h.id = d.hospital_id AND h.uuid = o.hospital_uuid
            JOIN svc_clinic.vet_hospital_affiliation a ON a.vet_id = v.id AND a.hospital_id = h.id AND a.ended_at IS NULL
            WHERE o.uuid = ? AND o.vet_uuid = ? AND o.status = 'OFFERED' AND o.respond_by > UTC_TIMESTAMP(6)
              AND r.status = 'MATCHING' AND r.expire_at > UTC_TIMESTAMP(6)
              AND ((r.channel = 'CHAT' AND d.accept_chat = 1) OR (r.channel = 'VIDEO' AND d.accept_video = 1))
            FOR SHARE
            """, (rs, n) -> rs.getInt(1), account.toString(), offerId.toString(), vet);
        if (valid.size() != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);

        jdbc.update("INSERT INTO active_vet_assignment (vet_uuid, request_uuid) VALUES (?, ?) ON DUPLICATE KEY UPDATE vet_uuid = vet_uuid", vet, requestUuid);
        var reservation = jdbc.query("SELECT request_uuid FROM active_vet_assignment WHERE vet_uuid = ? FOR UPDATE",
            (rs, n) -> rs.getString(1), vet);
        if (reservation.isEmpty() || !requestUuid.equals(reservation.get(0))) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        int matched = jdbc.update("""
            UPDATE consultation_request r JOIN match_offer o ON o.request_id = r.id
               SET r.status = 'MATCHED', r.assigned_vet_uuid = o.vet_uuid,
                   r.assigned_hospital_uuid = o.hospital_uuid, r.assigned_at = UTC_TIMESTAMP(6)
             WHERE r.id = ? AND r.status = 'MATCHING' AND r.expire_at > UTC_TIMESTAMP(6)
               AND o.uuid = ? AND o.status = 'OFFERED' AND o.respond_by > UTC_TIMESTAMP(6)
            """, requestId, offerId.toString());
        if (matched != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        jdbc.update("UPDATE match_offer SET status = 'SUPERSEDED', responded_at = UTC_TIMESTAMP(6) WHERE request_id = ? AND status = 'OFFERED' AND uuid <> ?", requestId, offerId.toString());
        if (jdbc.update("UPDATE match_offer SET status = 'ACCEPTED', responded_at = UTC_TIMESTAMP(6) WHERE uuid = ? AND status = 'OFFERED'", offerId.toString()) != 1)
            throw new IllegalStateException("Offer changed during acceptance");
        return new AcceptanceResponse(offerId, UUID.fromString(requestUuid), "MATCHED");
    }

    @Transactional
    public AssignmentReleaseResponse release(UUID account, UUID requestId) {
        var rows = jdbc.query("""
            SELECT caregiver_uuid, assigned_vet_uuid, status
              FROM consultation_request WHERE uuid = ? FOR UPDATE
            """, (rs, n) -> new String[] {rs.getString(1), rs.getString(2), rs.getString(3)}, requestId.toString());
        if (rows.size() != 1) throw new BusinessException(ErrorCode.NOT_FOUND, "매칭 요청을 찾을 수 없습니다.");
        String caregiver = rows.get(0)[0];
        String vet = rows.get(0)[1];
        boolean caregiverCall = account.toString().equals(caregiver);
        boolean vetCall = vet != null && !jdbc.query(
            "SELECT uuid FROM svc_clinic.veterinarian WHERE uuid = ? AND account_uuid = ?",
            (rs, n) -> rs.getString(1), vet, account.toString()).isEmpty();
        if (!caregiverCall && !vetCall) throw new BusinessException(ErrorCode.NOT_FOUND, "매칭 요청을 찾을 수 없습니다.");
        if (vet != null) {
            jdbc.update("DELETE FROM active_vet_assignment WHERE vet_uuid = ? AND request_uuid = ?", vet, requestId.toString());
        }
        return AssignmentReleaseResponse.released(requestId);
    }
}
