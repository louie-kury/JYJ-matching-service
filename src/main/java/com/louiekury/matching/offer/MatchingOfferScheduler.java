package com.louiekury.matching.offer;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "matching.offer.scheduler.enabled", havingValue = "true")
@RequiredArgsConstructor
public class MatchingOfferScheduler {

    private static final Logger log = LoggerFactory.getLogger(MatchingOfferScheduler.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    @Scheduled(fixedDelayString = "${matching.offer.scheduler.delay-ms:1000}")
    public void generate() {
        List<Long> requests;
        try {
            jdbc.update("UPDATE consultation_request SET status = 'EXPIRED' WHERE status = 'MATCHING' AND expire_at <= UTC_TIMESTAMP(6)");
            requests = jdbc.query("SELECT id FROM consultation_request WHERE status = 'MATCHING' AND expire_at > UTC_TIMESTAMP(6) ORDER BY id",
                (rs, n) -> rs.getLong(1));
        } catch (RuntimeException exception) {
            log.error("Unable to load pending matching requests", exception);
            return;
        }
        for (Long id : requests) {
            try {
                transactions.executeWithoutResult(status -> generateFor(id));
            } catch (RuntimeException exception) {
                log.error("Unable to generate matching offers for request {}", id, exception);
            }
        }
    }

    private void generateFor(long id) {
        var requests = jdbc.query("""
            SELECT origin_lat, origin_lng, channel, expire_at,
                   TIMESTAMPDIFF(SECOND, requested_at, UTC_TIMESTAMP(6)) AS elapsed
              FROM consultation_request WHERE id = ? AND status = 'MATCHING' AND expire_at > UTC_TIMESTAMP(6) FOR UPDATE
            """, (rs, n) -> new Request(rs.getDouble(1), rs.getDouble(2), rs.getString(3), rs.getTimestamp(4), rs.getLong(5)), id);
        if (requests.isEmpty()) return;
        Request request = requests.get(0);
        if (request.elapsed < 0) return;
        int wave = (int) Math.min(request.elapsed / 10, 4);
        int radius = new int[]{500, 1000, 1500, 5000, 10000}[wave];
        jdbc.update("UPDATE consultation_request SET search_radius_m = ? WHERE id = ?", radius, id);
        jdbc.update("UPDATE match_offer SET status = 'EXPIRED', responded_at = UTC_TIMESTAMP(6) WHERE request_id = ? AND status = 'OFFERED' AND respond_by <= UTC_TIMESTAMP(6)", id);
        jdbc.update("""
            UPDATE match_offer SET status = 'SUPERSEDED', responded_at = UTC_TIMESTAMP(6)
             WHERE request_id = ? AND status = 'OFFERED'
               AND EXISTS (SELECT 1 FROM active_vet_assignment a WHERE a.vet_uuid = match_offer.vet_uuid)
            """, id);
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM match_offer WHERE request_id = ? AND status = 'OFFERED' AND respond_by > UTC_TIMESTAMP(6)", Integer.class, id);
        if (pending != null && pending > 0) return;
        jdbc.update("INSERT INTO match_wave (uuid, request_id, wave_no, radius_m, started_at) VALUES (?, ?, ?, ?, UTC_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE id = id",
            UUID.randomUUID().toString(), id, wave, radius);
        Long waveId = jdbc.queryForObject("SELECT id FROM match_wave WHERE request_id = ? AND wave_no = ?", Long.class, id, wave);
        List<Candidate> candidates = jdbc.query("""
            SELECT v.uuid, h.uuid, h.latitude, h.longitude FROM svc_clinic.veterinarian v
            JOIN svc_clinic.vet_duty_session d ON d.vet_id = v.id AND d.ended_at IS NULL
            JOIN svc_clinic.hospital h ON h.id = d.hospital_id
            JOIN svc_clinic.vet_hospital_affiliation a ON a.vet_id = v.id AND a.hospital_id = h.id AND a.ended_at IS NULL
            WHERE v.is_available = 1 AND h.latitude IS NOT NULL AND h.longitude IS NOT NULL
              AND ((? = 'CHAT' AND d.accept_chat = 1) OR (? = 'VIDEO' AND d.accept_video = 1))
              AND NOT EXISTS (SELECT 1 FROM active_vet_assignment av WHERE av.vet_uuid = v.uuid)
              AND NOT EXISTS (SELECT 1 FROM match_offer previous WHERE previous.request_id = ? AND previous.vet_uuid = v.uuid)
            """, (rs, n) -> new Candidate(rs.getString(1), rs.getString(2),
                distance(request.latitude, request.longitude, rs.getDouble(3), rs.getDouble(4))), request.channel, request.channel, id);
        candidates.stream().filter(c -> c.distance <= radius)
            .sorted(Comparator.comparingDouble((Candidate c) -> c.distance).thenComparing(c -> c.vet))
            .findFirst().ifPresent(candidate -> jdbc.update("""
                INSERT INTO match_offer (uuid, request_id, wave_id, vet_uuid, hospital_uuid, distance_m, score, status, offered_at, respond_by)
                SELECT ?, ?, ?, ?, ?, ?, 0, 'OFFERED', UTC_TIMESTAMP(6), LEAST(UTC_TIMESTAMP(6) + INTERVAL 5 SECOND, expire_at)
                  FROM consultation_request WHERE id = ? AND status = 'MATCHING' AND expire_at > UTC_TIMESTAMP(6)
                """, UUID.randomUUID().toString(), id, waveId, candidate.vet, candidate.hospital, (int) Math.round(candidate.distance), id));
    }

    private static double distance(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371000 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0, 1 - a)));
    }

    private static final class Request {
        private final double latitude;
        private final double longitude;
        private final String channel;
        private final java.sql.Timestamp expireAt;
        private final long elapsed;

        private Request(double latitude, double longitude, String channel, java.sql.Timestamp expireAt, long elapsed) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.channel = channel;
            this.expireAt = expireAt;
            this.elapsed = elapsed;
        }
    }

    private static final class Candidate {
        private final String vet;
        private final String hospital;
        private final double distance;

        private Candidate(String vet, String hospital, double distance) {
            this.vet = vet;
            this.hospital = hospital;
            this.distance = distance;
        }
    }
}
