package com.louiekury.matching.request;

import com.louiekury.matching.offer.MatchingOfferScheduler;
import com.louiekury.matching.offer.VeterinarianOfferService;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.service.MatchingRequestService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.louiekury.matching.shared.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 이 스케줄러는 전체 대기 요청을 처리하므로 빈 전용 테스트 DB에서만 실행합니다. */
@EnabledIfEnvironmentVariable(named = "MATCHING_SCHEDULER_ISOLATED_DB", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
class MatchingOfferSchedulerIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired MatchingRequestService requests;
    @Autowired VeterinarianOfferService offerService;
    @MockitoBean ConsultationRequestVerifier verifier;
    private final UUID owner = UUID.randomUUID();
    private final UUID firstVet = UUID.randomUUID();
    private final UUID secondVet = UUID.randomUUID();
    private final UUID firstHospital = UUID.randomUUID();
    private final UUID secondHospital = UUID.randomUUID();
    private UUID requestId;
    private MatchingOfferScheduler scheduler;

    @BeforeEach void prepare() {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE status = 'MATCHING'", Integer.class),
            "스케줄러 테스트에는 다른 대기 요청이 없는 전용 DB가 필요합니다");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM svc_clinic.veterinarian", Integer.class),
            "스케줄러 테스트에는 수의사 데이터가 없는 전용 DB가 필요합니다");
        scheduler = new MatchingOfferScheduler(jdbc, new TransactionTemplate(transactionManager));
        requestId = requests.create(MatchingRequestInput.of(owner, UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID().toString(), "CHAT", false, BigDecimal.ZERO, BigDecimal.ZERO, "test", List.of())).getId();
    }

    @AfterEach void cleanup() {
        if (requestId == null) return;
        jdbc.update("DELETE FROM active_vet_assignment WHERE vet_uuid IN (?, ?)", firstVet.toString(), secondVet.toString());
        jdbc.update("DELETE FROM match_offer WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM match_wave WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", owner.toString());
        for (UUID vet : List.of(firstVet, secondVet)) {
            jdbc.update("DELETE FROM svc_clinic.vet_duty_session WHERE vet_id IN (SELECT id FROM svc_clinic.veterinarian WHERE uuid = ?)", vet.toString());
            jdbc.update("DELETE FROM svc_clinic.vet_hospital_affiliation WHERE vet_id IN (SELECT id FROM svc_clinic.veterinarian WHERE uuid = ?)", vet.toString());
            jdbc.update("DELETE FROM svc_clinic.veterinarian WHERE uuid = ?", vet.toString());
        }
        jdbc.update("DELETE FROM svc_clinic.hospital WHERE uuid IN (?, ?)", firstHospital.toString(), secondHospital.toString());
    }

    private void age(int seconds) {
        jdbc.update("UPDATE consultation_request SET requested_at = UTC_TIMESTAMP(6) - INTERVAL ? SECOND, expire_at = UTC_TIMESTAMP(6) + INTERVAL ? SECOND WHERE uuid = ?",
            seconds, Math.max(60 - seconds, 0), requestId.toString());
    }

    @ParameterizedTest
    @CsvSource({"0,500", "9,500", "10,1000", "19,1000", "20,1500", "29,1500", "30,5000", "39,5000", "40,10000", "59,10000"})
    void searchRadiusChangesAtEachTimeBoundary(int seconds, int expectedRadius) {
        age(seconds);
        scheduler.generate();
        assertEquals(expectedRadius, jdbc.queryForObject("SELECT search_radius_m FROM consultation_request WHERE uuid = ?", Integer.class, requestId.toString()));
    }

    @Test void deadlineExpiresWithoutCreatingOffer() {
        age(60);
        scheduler.generate();
        assertEquals("EXPIRED", jdbc.queryForObject("SELECT status FROM consultation_request WHERE uuid = ?", String.class, requestId.toString()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM match_offer WHERE request_id = (SELECT id FROM consultation_request WHERE uuid = ?)", Integer.class, requestId.toString()));
    }

    @Test void nearerCandidateGetsOfferFirstAndNextWaitsForDeadline() {
        candidate(firstVet, firstHospital, "0.001000");
        candidate(secondVet, secondHospital, "0.002000");
        scheduler.generate();
        assertEquals(List.of(firstVet.toString()), offeredVeterinarians());
        assertEquals(5_000_000L, jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND, offered_at, respond_by) FROM match_offer WHERE vet_uuid = ?", Long.class, firstVet.toString()));
        scheduler.generate();
        assertEquals(List.of(firstVet.toString()), offeredVeterinarians());
        jdbc.update("UPDATE match_offer SET respond_by = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE vet_uuid = ?", firstVet.toString());
        scheduler.generate();
        assertEquals(List.of(secondVet.toString()), offeredVeterinarians());
    }

    @Test void sameVeterinarianCannotAcceptTwoRequestsConcurrently() throws Exception {
        candidate(firstVet, firstHospital, "0.001000");
        UUID secondRequest = requests.create(MatchingRequestInput.of(owner, UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID().toString(), "CHAT", false, BigDecimal.ZERO, BigDecimal.ZERO, "test", List.of())).getId();
        scheduler.generate();
        UUID firstOffer = offerId(requestId);
        UUID secondOffer = offerId(secondRequest);
        UUID account = vetAccount(firstVet);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var first = pool.submit(() -> { start.await(); return tryAccept(account, firstOffer); });
            var second = pool.submit(() -> { start.await(); return tryAccept(account, secondOffer); });
            start.countDown();
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM active_vet_assignment WHERE vet_uuid = ?", Integer.class, firstVet.toString()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE caregiver_uuid = ? AND status = 'MATCHED'", Integer.class, owner.toString()));
        } finally { pool.shutdownNow(); }
    }

    @Test void acceptanceAndCancellationHaveOnlyOneWinner() throws Exception {
        candidate(firstVet, firstHospital, "0.001000");
        scheduler.generate();
        UUID offer = offerId(requestId);
        UUID account = vetAccount(firstVet);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var accept = pool.submit(() -> { start.await(); return tryAccept(account, offer); });
            var cancel = pool.submit(() -> { start.await(); return requests.cancel(owner, requestId); });
            start.countDown();
            boolean accepted = accept.get(10, TimeUnit.SECONDS);
            boolean cancelled = cancel.get(10, TimeUnit.SECONDS);
            assertNotEquals(accepted, cancelled);
            assertEquals(accepted ? "MATCHED" : "CANCELLED", jdbc.queryForObject("SELECT status FROM consultation_request WHERE uuid = ?", String.class, requestId.toString()));
        } finally { pool.shutdownNow(); }
    }

    private boolean tryAccept(UUID account, UUID offer) {
        try { offerService.accept(account, offer); return true; }
        catch (BusinessException conflict) { return false; }
    }

    private UUID offerId(UUID request) {
        return UUID.fromString(jdbc.queryForObject("SELECT o.uuid FROM match_offer o JOIN consultation_request r ON r.id = o.request_id WHERE r.uuid = ? AND o.vet_uuid = ?", String.class, request.toString(), firstVet.toString()));
    }

    private UUID vetAccount(UUID vet) {
        return UUID.fromString(jdbc.queryForObject("SELECT account_uuid FROM svc_clinic.veterinarian WHERE uuid = ?", String.class, vet.toString()));
    }

    private List<String> offeredVeterinarians() {
        return jdbc.queryForList("SELECT vet_uuid FROM match_offer WHERE request_id = (SELECT id FROM consultation_request WHERE uuid = ?) AND status = 'OFFERED'", String.class, requestId.toString());
    }

    private void candidate(UUID vet, UUID hospital, String longitude) {
        jdbc.update("INSERT INTO svc_clinic.hospital (uuid, name, latitude, longitude, created_at, updated_at) VALUES (?, 'test', 0, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", hospital.toString(), new BigDecimal(longitude));
        jdbc.update("INSERT INTO svc_clinic.veterinarian (uuid, account_uuid, name, major, specialty, license_no, is_available, status, created_at, updated_at) VALUES (?, ?, 'test', 'test', 'test', ?, 1, 'ACTIVE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", vet.toString(), UUID.randomUUID().toString(), vet.toString());
        Long vetId = jdbc.queryForObject("SELECT id FROM svc_clinic.veterinarian WHERE uuid = ?", Long.class, vet.toString());
        Long hospitalId = jdbc.queryForObject("SELECT id FROM svc_clinic.hospital WHERE uuid = ?", Long.class, hospital.toString());
        jdbc.update("INSERT INTO svc_clinic.vet_hospital_affiliation (uuid, vet_id, hospital_id, started_at) VALUES (?, ?, ?, UTC_TIMESTAMP(6))", UUID.randomUUID().toString(), vetId, hospitalId);
        jdbc.update("INSERT INTO svc_clinic.vet_duty_session (uuid, vet_id, hospital_id, accept_chat, accept_video, service_radius_m, origin_lat, origin_lng, started_at) VALUES (?, ?, ?, 1, 1, 10000, 0, 0, UTC_TIMESTAMP(6))", UUID.randomUUID().toString(), vetId, hospitalId);
    }
}
