package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.in.CancelMatchingRequestUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.service.MatchingRequestService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "MATCHING_DB_INTEGRATION", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
class MatchingCancellationIntegrationTest {
    @Autowired MatchingRequestService requests;
    @Autowired CancelMatchingRequestUseCase cancellation;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ConsultationRequestVerifier verifier;
    private final UUID owner = UUID.randomUUID();
    @BeforeEach void authenticate() { when(verifier.authenticate("owner")).thenReturn(owner); }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", owner.toString());
    }
    private MatchingRequest create(String key) {
        return requests.create(MatchingRequestInput.of(owner, UUID.randomUUID(), UUID.randomUUID(), key, "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of()));
    }
    private String stored(UUID id) { return requests.find(owner, id).orElseThrow().getStatus(); }
    @Test void repeatedCancellationPersistsOneCancelledState() {
        UUID id = create("repeat").getId();
        assertTrue(cancellation.cancel("owner", id));
        assertTrue(cancellation.cancel("owner", id));
        assertEquals("CANCELLED", stored(id));
        assertFalse(requests.assign(id, UUID.randomUUID(), UUID.randomUUID()));
    }
    @Test void overdueCancellationCommitsExpiredState() {
        UUID id = create("overdue").getId();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", id.toString());
        assertFalse(cancellation.cancel("owner", id));
        assertEquals("EXPIRED", stored(id));
        assertFalse(requests.assign(id, UUID.randomUUID(), UUID.randomUUID()));
    }
    @Test void atDatabaseDeadlineCancellationCommitsExpiredState() {
        UUID id = create("deadline").getId();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) WHERE uuid = ?", id.toString());
        assertFalse(cancellation.cancel("owner", id));
        assertEquals("EXPIRED", stored(id));
    }
    @Test void concurrentCancellationsAreBothSuccessful() throws Exception {
        UUID id = create("cancel-race").getId();
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var one = pool.submit(() -> { start.await(); return cancellation.cancel("owner", id); });
            var two = pool.submit(() -> { start.await(); return cancellation.cancel("owner", id); });
            start.countDown();
            assertTrue(one.get(10, TimeUnit.SECONDS));
            assertTrue(two.get(10, TimeUnit.SECONDS));
            assertEquals("CANCELLED", stored(id));
        } finally { pool.shutdownNow(); }
    }
    @Test void cancellationAndAssignmentHaveExactlyOneWinner() throws Exception {
        UUID id = create("assign-race").getId();
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var cancel = pool.submit(() -> { start.await(); return cancellation.cancel("owner", id); });
            var assign = pool.submit(() -> { start.await(); return requests.assign(id, UUID.randomUUID(), UUID.randomUUID()); });
            start.countDown();
            boolean cancelled = cancel.get(10, TimeUnit.SECONDS);
            boolean assigned = assign.get(10, TimeUnit.SECONDS);
            assertNotEquals(cancelled, assigned);
            assertEquals(cancelled ? "CANCELLED" : "MATCHED", stored(id));
        } finally { pool.shutdownNow(); }
    }
    @Test void overdueCancellationAndExpirationProduceExpiredState() throws Exception {
        UUID id = create("expire-race").getId();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", id.toString());
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var cancel = pool.submit(() -> { start.await(); return cancellation.cancel("owner", id); });
            var expire = pool.submit(() -> { start.await(); return requests.expire(id); });
            start.countDown();
            assertFalse(cancel.get(10, TimeUnit.SECONDS));
            expire.get(10, TimeUnit.SECONDS);
            assertEquals("EXPIRED", stored(id));
        } finally { pool.shutdownNow(); }
    }
}
