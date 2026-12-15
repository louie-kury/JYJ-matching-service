package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.JdbcConnectionStore;
import com.louiekury.matching.request.adapter.out.persistence.JdbcMatchingRequestStore;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.shared.exception.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Run only against a disposable MySQL instance prepared by prod-legacy-isolated-mysql.sql and the candidate migration. */
@EnabledIfEnvironmentVariable(named = "I48_ISOLATED_MYSQL_URL", matches = ".+")
class LegacyProductionCompatibilityIntegrationTest {
    private static final UUID REQUEST = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID GUARDIAN = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID VET = UUID.fromString("00000000-0000-4000-8000-000000000005");
    private final DriverManagerDataSource source = new DriverManagerDataSource(System.getenv("I48_ISOLATED_MYSQL_URL"), "root", "isolated-test-only");
    private final JdbcTemplate jdbc = new JdbcTemplate(source);
    private final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(source));

    @Test void migrationPreservesLegacyAssignmentAndData() {
        assertEquals("MATCHED", jdbc.queryForObject("SELECT status FROM consultation_request WHERE id=1", String.class));
        assertEquals("ASSIGNED", jdbc.queryForObject("SELECT original_status FROM migration_48_legacy_status WHERE request_uuid=?", String.class, REQUEST.toString()));
        assertEquals("storedhash", jdbc.queryForObject("SELECT geohash FROM consultation_request WHERE id=1", String.class));
        assertEquals("storedregion", jdbc.queryForObject("SELECT region FROM consultation_request WHERE id=1", String.class));
        assertEquals(REQUEST.toString(), jdbc.queryForObject("SELECT request_uuid FROM active_vet_assignment WHERE vet_uuid=?", String.class, VET.toString()));
        assertEquals("ACCEPTED", jdbc.queryForObject("SELECT status FROM match_offer WHERE id=1", String.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM match_wave WHERE id=1 AND request_id=1", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM request_symptom WHERE request_id=1", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox WHERE id=1 AND event_type='test-event'", Integer.class));
        assertEquals("IN_PROGRESS", jdbc.queryForObject("SELECT status FROM svc_care.consultation WHERE id=1", String.class));
        assertEquals("LIVE", jdbc.queryForObject("SELECT status FROM svc_care.video_session WHERE id=1", String.class));
        assertEquals("OPEN", jdbc.queryForObject("SELECT status FROM svc_care.chat_room WHERE id=1", String.class));
    }

    @Test void liveSessionReusesExistingRoom() {
        tx.executeWithoutResult(status -> {
            var result = new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "live-retry");
            assertEquals("synthetic-room", result.getRoomName());
            assertEquals("LIVE", jdbc.queryForObject("SELECT status FROM svc_care.video_session WHERE id=1", String.class));
            status.setRollbackOnly();
        });
    }

    @Test void otherAccountCannotReuseLiveRoom() {
        tx.executeWithoutResult(status -> {
            assertThrows(BusinessException.class, () -> new JdbcConnectionStore(jdbc).createOrGet(UUID.randomUUID(), REQUEST, "other-account"));
            status.setRollbackOnly();
        });
    }

    @Test void closedLiveSessionCannotBeReused() {
        tx.executeWithoutResult(status -> {
            jdbc.update("UPDATE svc_care.video_session SET ended_at=UTC_TIMESTAMP() WHERE id=1");
            assertThrows(BusinessException.class, () -> new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "ended-live"));
            status.setRollbackOnly();
        });
    }

    @Test void endedSessionCannotBeReused() {
        tx.executeWithoutResult(status -> {
            jdbc.update("UPDATE svc_care.video_session SET status='ENDED' WHERE id=1");
            assertThrows(BusinessException.class, () -> new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "ended"));
            status.setRollbackOnly();
        });
    }

    @Test void liveRoomCannotBeReusedBeforeConsultationIsInProgress() {
        tx.executeWithoutResult(status -> {
            jdbc.update("UPDATE svc_care.consultation SET status='READY' WHERE id=1");
            assertThrows(BusinessException.class, () -> new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "live-not-in-progress"));
            status.setRollbackOnly();
        });
    }

    @Test void readySessionRemainsReusable() {
        tx.executeWithoutResult(status -> {
            jdbc.update("UPDATE svc_care.video_session SET status='READY' WHERE id=1");
            assertEquals("synthetic-room", new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "ready-retry").getRoomName());
            status.setRollbackOnly();
        });
    }

    @Test void otherProviderCannotBeReused() {
        tx.executeWithoutResult(status -> {
            jdbc.update("UPDATE svc_care.video_session SET provider='WEBRTC' WHERE id=1");
            assertThrows(BusinessException.class, () -> new JdbcConnectionStore(jdbc).createOrGet(GUARDIAN, REQUEST, "wrong-provider"));
            status.setRollbackOnly();
        });
    }

    @Test void existingActiveVeterinarianCannotBeAssignedAgain() {
        tx.executeWithoutResult(status -> {
            assertThrows(org.springframework.dao.DuplicateKeyException.class,
                () -> jdbc.update("INSERT INTO active_vet_assignment (vet_uuid, request_uuid) VALUES (?, ?)",
                    VET.toString(), UUID.randomUUID().toString()));
            status.setRollbackOnly();
        });
    }

    @Test void sameIdempotencyKeyWithDifferentInputIsRejected() {
        tx.executeWithoutResult(status -> {
            UUID caregiver = UUID.randomUUID();
            UUID subject = UUID.fromString("00000000-0000-4000-8000-000000000001");
            var first = MatchingRequestInput.of(caregiver, UUID.randomUUID(), subject, "same-key", "CHAT", false,
                new BigDecimal("37.1"), new BigDecimal("127.1"), null, List.of());
            var changed = MatchingRequestInput.of(caregiver, UUID.randomUUID(), subject, "same-key", "CHAT", false,
                new BigDecimal("37.1"), new BigDecimal("127.1"), null, List.of());
            var store = new JdbcMatchingRequestStore(jdbc);
            store.createOrGet(first);
            assertThrows(com.louiekury.matching.request.application.exception.IdempotencyConflictException.class,
                () -> store.createOrGet(changed));
            status.setRollbackOnly();
        });
    }

    @Test void newRequestAndRetryWorkWithoutFabricatingLegacyLocation() {
        tx.executeWithoutResult(status -> {
            var input = MatchingRequestInput.of(UUID.randomUUID(), UUID.randomUUID(),
                UUID.fromString("00000000-0000-4000-8000-000000000001"), "new-key", "CHAT", false,
                new BigDecimal("37.1"), new BigDecimal("127.1"), null, List.of(), "Test pet");
            var store = new JdbcMatchingRequestStore(jdbc);
            var first = store.createOrGet(input);
            var retry = store.createOrGet(input);
            assertEquals(first.getId(), retry.getId());
            assertNull(jdbc.queryForObject("SELECT region FROM consultation_request WHERE uuid=?", String.class, first.getId().toString()));
            status.setRollbackOnly();
        });
    }
}
