package com.louiekury.matching.request;

import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.service.MatchingRequestService;
import com.louiekury.matching.request.application.port.in.GetMatchingStatusUseCase;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.when;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MATCHING_DB_INTEGRATION", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
class MatchingRequestIntegrationTest {
    @Autowired MatchingRequestService service;
    @Autowired GetMatchingStatusUseCase status;
    @MockitoBean ConsultationRequestVerifier verifier;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    UUID owner = UUID.randomUUID();
    UUID pet = UUID.randomUUID();
    UUID subject = UUID.randomUUID();
    UUID media = UUID.randomUUID();

    @AfterEach void clear() {
        jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", owner.toString());
    }

    MatchingRequestInput input(String key, UUID petId) {
        return MatchingRequestInput.of(owner, petId, subject, key, "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "아파요", List.of(media));
    }

    @Test void savesAndReadsRequestOnlyForOwner() {
        MatchingRequest saved = service.create(input("request-1", pet));
        MatchingRequest read = service.find(owner, saved.getId()).orElseThrow();
        assertEquals(List.of(media), read.getMediaIds());
        assertNull(read.getVeterinarianId());
        assertEquals("MATCHING", read.getStatus());
        assertEquals(Duration.ofSeconds(60), Duration.between(read.getRequestedAt(), read.getExpiresAt()));
        assertEquals(500, jdbc.queryForObject("SELECT search_radius_m FROM consultation_request WHERE uuid = ?", Integer.class, saved.getId().toString()));
        assertTrue(service.find(UUID.randomUUID(), saved.getId()).isEmpty());
    }

    @Test void retriesReturnSameRequestAndDifferentInputConflicts() {
        MatchingRequest first = service.create(input("request-1", pet));
        assertEquals(first.getId(), service.create(input("request-1", pet)).getId());
        assertThrows(IdempotencyConflictException.class, () -> service.create(input("request-1", UUID.randomUUID())));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE caregiver_uuid = ?", Integer.class, owner.toString()));
    }

    @Test void differentOwnersCanUseTheSameIdempotencyKeyIndependently() {
        UUID otherOwner = UUID.randomUUID();
        try {
            MatchingRequest first = service.create(input("shared-key", pet));
            MatchingRequestInput otherInput = MatchingRequestInput.of(otherOwner, pet, subject, "shared-key", "CHAT", false,
                new BigDecimal("37.5"), new BigDecimal("127.0"), "아파요", List.of());
            MatchingRequest second = service.create(otherInput);

            assertNotEquals(first.getId(), second.getId());
            assertEquals(first.getId(), service.create(input("shared-key", pet)).getId());
            assertEquals(second.getId(), service.create(otherInput).getId());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE caregiver_uuid = ?", Integer.class, owner.toString()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE caregiver_uuid = ?", Integer.class, otherOwner.toString()));
        } finally {
            jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", otherOwner.toString());
            jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", otherOwner.toString());
        }
    }

    @Test void idempotencyKeysAreCaseSensitive() {
        assertNotEquals(service.create(input("Key", pet)).getId(), service.create(input("key", pet)).getId());
    }

    @Test void invalidCoordinatesAndLongSymptomAreRejected() {
        MatchingRequestInput base = input("request-1", pet);
        assertThrows(IllegalArgumentException.class, () -> service.create(MatchingRequestInput.of(owner, pet, subject, "x", "CHAT", false, new BigDecimal("90.1"), base.getLongitude(), null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> service.create(MatchingRequestInput.of(owner, pet, subject, "x", "CHAT", false, base.getLatitude(), base.getLongitude(), "a".repeat(201), List.of())));
    }

    @Test void cancelledOrExpiredRequestCannotBeAssigned() {
        MatchingRequest cancelled = service.create(input("cancel", pet));
        assertFalse(service.cancel(UUID.randomUUID(), cancelled.getId()));
        assertTrue(service.cancel(owner, cancelled.getId()));
        assertFalse(service.assign(cancelled.getId(), UUID.randomUUID(), UUID.randomUUID()));
        MatchingRequest expired = service.create(input("expire", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", expired.getId().toString());
        assertFalse(service.assign(expired.getId(), UUID.randomUUID(), UUID.randomUUID()));
        assertTrue(service.expire(expired.getId()));
        assertEquals("EXPIRED", service.find(owner, expired.getId()).orElseThrow().getStatus());
    }

    @Test void assignmentWaitingForLockCannotSucceedAfterExpiration() throws Exception {
        assertExpiredWhileWaitingForLock(false);
    }

    @Test void cancellationWaitingForLockCannotSucceedAfterExpiration() throws Exception {
        assertExpiredWhileWaitingForLock(true);
    }

    private void assertExpiredWhileWaitingForLock(boolean cancel) throws Exception {
        MatchingRequest request = service.create(input("wait-for-lock", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) + INTERVAL 3 SECOND WHERE uuid = ?", request.getId().toString());
        var executor = Executors.newSingleThreadExecutor();
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT id FROM consultation_request WHERE uuid = ? FOR UPDATE")) {
                lock.setString(1, request.getId().toString());
                try (var result = lock.executeQuery()) { assertTrue(result.next()); }
            }
            var update = executor.submit(() -> cancel ? service.cancel(owner, request.getId()) : service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID()));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) == 0 && System.nanoTime() < deadline) Thread.sleep(25);
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) > 0, "상태 변경이 행 잠금을 기다려야 합니다");
            while (Boolean.FALSE.equals(jdbc.queryForObject("SELECT UTC_TIMESTAMP(6) >= expire_at FROM consultation_request WHERE uuid = ?", Boolean.class, request.getId().toString())) && System.nanoTime() < deadline) Thread.sleep(25);
            assertTrue(jdbc.queryForObject("SELECT UTC_TIMESTAMP(6) >= expire_at FROM consultation_request WHERE uuid = ?", Boolean.class, request.getId().toString()));
            connection.commit();
            assertFalse(update.get(10, TimeUnit.SECONDS));
            assertEquals("MATCHING", service.find(owner, request.getId()).orElseThrow().getStatus());
        } finally { executor.shutdownNow(); }
    }

    @Test void concurrentAssignmentsHaveOneWinner() throws Exception {
        MatchingRequest request = service.create(input("race", pet));
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var first = executor.submit(() -> { start.await(); return service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID()); });
            var second = executor.submit(() -> { start.await(); return service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID()); });
            start.countDown();
            assertNotEquals(first.get(), second.get());
            assertEquals("MATCHED", service.find(owner, request.getId()).orElseThrow().getStatus());
        } finally { executor.shutdownNow(); }
    }

    @Test void cancelAndAssignmentCannotBothWin() throws Exception {
        MatchingRequest request = service.create(input("cancel-race", pet));
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var cancel = executor.submit(() -> { start.await(); return service.cancel(owner, request.getId()); });
            var assign = executor.submit(() -> { start.await(); return service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID()); });
            start.countDown();
            assertNotEquals(cancel.get(), assign.get());
            String status = service.find(owner, request.getId()).orElseThrow().getStatus();
            assertTrue(status.equals("CANCELLED") || status.equals("MATCHED"));
        } finally { executor.shutdownNow(); }
    }

    @Test void concurrentRetriesCreateOneRequest() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var first = executor.submit(() -> { start.await(); return service.create(input("retry", pet)); });
            var second = executor.submit(() -> { start.await(); return service.create(input("retry", pet)); });
            start.countDown();
            assertEquals(first.get().getId(), second.get().getId());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consultation_request WHERE caregiver_uuid = ?", Integer.class, owner.toString()));
        } finally { executor.shutdownNow(); }
    }
    @Test void ownerStatusReadPreservesUnexpiredRequest() {
        MatchingRequest request = service.create(input("status-live", pet));
        when(verifier.authenticate("owner")).thenReturn(owner);
        assertEquals("MATCHING", status.getMatchingStatus("owner", request.getId()).getStatus());
        assertEquals("MATCHING", service.find(owner, request.getId()).orElseThrow().getStatus());
    }

    @Test void ownerStatusReadExpiresOverdueRequest() {
        MatchingRequest request = service.create(input("status-overdue", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", request.getId().toString());
        when(verifier.authenticate("owner")).thenReturn(owner);
        assertEquals("MATCHING", service.find(owner, request.getId()).orElseThrow().getStatus());
        assertEquals("EXPIRED", status.getMatchingStatus("owner", request.getId()).getStatus());
        assertEquals("EXPIRED", service.find(owner, request.getId()).orElseThrow().getStatus());
    }

    @Test void otherOwnerCannotExpireOverdueRequest() {
        MatchingRequest request = service.create(input("status-other", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", request.getId().toString());
        when(verifier.authenticate("other")).thenReturn(UUID.randomUUID());
        assertThrows(BusinessException.class, () -> status.getMatchingStatus("other", request.getId()));
        assertEquals("MATCHING", service.find(owner, request.getId()).orElseThrow().getStatus());
    }

    @Test void statusReadAndAssignmentCannotProduceConflictingResults() throws Exception {
        MatchingRequest request = service.create(input("status-race", pet));
        when(verifier.authenticate("owner")).thenReturn(owner);
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var read = executor.submit(() -> { start.await(); return status.getMatchingStatus("owner", request.getId()); });
            var assign = executor.submit(() -> { start.await(); return service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID()); });
            start.countDown();
            MatchingRequest observed = read.get(10, TimeUnit.SECONDS);
            boolean assigned = assign.get(10, TimeUnit.SECONDS);
            MatchingRequest stored = service.find(owner, request.getId()).orElseThrow();
            if (assigned) {
                assertEquals("MATCHED", stored.getStatus());
                assertTrue(observed.getStatus().equals("MATCHING") || observed.getStatus().equals("MATCHED"));
            } else {
                assertEquals("EXPIRED", stored.getStatus());
                assertEquals("EXPIRED", observed.getStatus());
            }
        } finally { executor.shutdownNow(); }
    }

    @Test void requestDueAtDatabaseTimeExpiresOnStatusRead() {
        MatchingRequest request = service.create(input("status-boundary", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) WHERE uuid = ?", request.getId().toString());
        when(verifier.authenticate("owner")).thenReturn(owner);
        assertEquals("EXPIRED", status.getMatchingStatus("owner", request.getId()).getStatus());
        assertEquals("EXPIRED", service.find(owner, request.getId()).orElseThrow().getStatus());
    }

    @Test void statusReadAndCancellationCannotProduceConflictingResults() throws Exception {
        MatchingRequest request = service.create(input("status-cancel-race", pet));
        when(verifier.authenticate("owner")).thenReturn(owner);
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            var read = executor.submit(() -> { start.await(); return status.getMatchingStatus("owner", request.getId()); });
            var cancel = executor.submit(() -> { start.await(); return service.cancel(owner, request.getId()); });
            start.countDown();
            MatchingRequest observed = read.get(10, TimeUnit.SECONDS);
            boolean cancelled = cancel.get(10, TimeUnit.SECONDS);
            MatchingRequest stored = service.find(owner, request.getId()).orElseThrow();
            if (cancelled) {
                assertEquals("CANCELLED", stored.getStatus());
                assertTrue(observed.getStatus().equals("MATCHING") || observed.getStatus().equals("CANCELLED"));
            } else {
                assertEquals("EXPIRED", stored.getStatus());
                assertEquals("EXPIRED", observed.getStatus());
            }
        } finally { executor.shutdownNow(); }
    }

    @Test void overdueStatusReadAndAssignmentRaceExpiresRequest() throws Exception {
        assertOverdueStatusReadRace(false);
    }

    @Test void overdueStatusReadAndCancellationRaceExpiresRequest() throws Exception {
        assertOverdueStatusReadRace(true);
    }

    private void assertOverdueStatusReadRace(boolean cancel) throws Exception {
        MatchingRequest request = service.create(input("overdue-status-race", pet));
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?",
            request.getId().toString());
        when(verifier.authenticate("owner")).thenReturn(owner);
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            var read = executor.submit(() -> {
                ready.countDown();
                start.await();
                return status.getMatchingStatus("owner", request.getId());
            });
            var transition = executor.submit(() -> {
                ready.countDown();
                start.await();
                return cancel ? service.cancel(owner, request.getId())
                    : service.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID());
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertFalse(transition.get(10, TimeUnit.SECONDS));
            assertEquals("EXPIRED", read.get(10, TimeUnit.SECONDS).getStatus());
            assertEquals("EXPIRED", service.find(owner, request.getId()).orElseThrow().getStatus());
        } finally {
            executor.shutdownNow();
        }
    }

}
