package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.out.JdbcConnectionStore;
import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import com.louiekury.matching.shared.exception.BusinessException;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "I40_ISOLATED_MYSQL_URL", matches = ".+")
class IsolatedMysqlConnectionIntegrationTest {
    @Test void concurrentRequestsCreateOneConsultationAndRoomAndRejectWrongUsers() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("I40_ISOLATED_MYSQL_URL"), "root", "isolated-test-only");
        var jdbc = new JdbcTemplate(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var store = new JdbcConnectionStore(jdbc);
        var request = UUID.randomUUID(); var guardian = UUID.randomUUID(); var vet = UUID.randomUUID();
        var account = UUID.randomUUID(); var hospital = UUID.randomUUID(); var subject = UUID.randomUUID();
        jdbc.update("INSERT INTO svc_care.medical_subject (id, uuid) VALUES (?, ?)", Math.abs(subject.getMostSignificantBits()), subject.toString());
        jdbc.update("INSERT INTO svc_clinic.veterinarian (uuid, account_uuid) VALUES (?, ?)", vet.toString(), account.toString());
        jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, 'VIDEO', false, 'MATCHED', ?, ?)", request.toString(), guardian.toString(), UUID.randomUUID().toString(), subject.toString(), vet.toString(), hospital.toString());
        var pool = Executors.newFixedThreadPool(6);
        try {
            var jobs = IntStream.range(0, 12).<java.util.concurrent.Callable<String>>mapToObj(i -> () ->
                tx.execute(status -> store.createOrGet(i % 2 == 0 ? guardian : account, request, "key-" + i).getRoomName())).toList();
            var results = pool.invokeAll(jobs);
            String room = results.get(0).get();
            for (var result : results) assertEquals(room, result.get());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM svc_care.consultation WHERE request_uuid=?", Integer.class, request.toString()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM svc_care.video_session WHERE room_key=?", Integer.class, room));
            assertThrows(BusinessException.class, () -> tx.execute(status -> store.createOrGet(UUID.randomUUID(), request, "other")));
            assertEquals(room, tx.execute(status -> store.createOrGet(guardian, request, "key-0")).getRoomName());
            var other = UUID.randomUUID();
            jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, 'VIDEO', false, 'MATCHED', ?, ?)", other.toString(), guardian.toString(), UUID.randomUUID().toString(), subject.toString(), vet.toString(), hospital.toString());
            assertThrows(IdempotencyConflictException.class, () -> tx.execute(status -> store.createOrGet(guardian, other, "key-0")));
        } finally { pool.shutdown(); pool.awaitTermination(10, TimeUnit.SECONDS); }
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MATCHING", "CANCELLED", "EXPIRED"})
    void requestMustBeMatchedBeforeCreatingAConnection(String requestStatus) {
        var source = new DriverManagerDataSource(System.getenv("I40_ISOLATED_MYSQL_URL"), "root", "isolated-test-only");
        var jdbc = new JdbcTemplate(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var store = new JdbcConnectionStore(jdbc);
        var request = UUID.randomUUID();
        var guardian = UUID.randomUUID();
        jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, 'VIDEO', false, ?, ?, ?)",
            request.toString(), guardian.toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString(),
            requestStatus, UUID.randomUUID().toString(), UUID.randomUUID().toString());
        var error = assertThrows(BusinessException.class,
            () -> tx.execute(status -> store.createOrGet(guardian, request, "not-matched")));
        assertEquals(com.louiekury.matching.shared.exception.ErrorCode.STATE_CONFLICT, error.getErrorCode());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM svc_care.consultation WHERE request_uuid=?", Integer.class, request.toString()));
    }

    @Test void missingAssignmentCannotCreateAConnection() {
        var source = new DriverManagerDataSource(System.getenv("I40_ISOLATED_MYSQL_URL"), "root", "isolated-test-only");
        var jdbc = new JdbcTemplate(source);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var store = new JdbcConnectionStore(jdbc);
        var request = UUID.randomUUID();
        var guardian = UUID.randomUUID();
        jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, 'VIDEO', false, 'MATCHED', NULL, NULL)",
            request.toString(), guardian.toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        var error = assertThrows(BusinessException.class,
            () -> tx.execute(status -> store.createOrGet(guardian, request, "missing-assignment")));
        assertEquals(com.louiekury.matching.shared.exception.ErrorCode.STATE_CONFLICT, error.getErrorCode());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM svc_care.consultation WHERE request_uuid=?", Integer.class, request.toString()));
    }

    @Test void databaseFailureAfterIdempotencyInsertRollsBackTransaction() {
        var source = new DriverManagerDataSource(System.getenv("I40_ISOLATED_MYSQL_URL"), "root", "isolated-test-only");
        var jdbc = new JdbcTemplate(source);
        var failingJdbc = org.mockito.Mockito.spy(jdbc);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var request = UUID.randomUUID();
        var guardian = UUID.randomUUID();
        jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, 'VIDEO', false, 'MATCHED', ?, ?)",
            request.toString(), guardian.toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString(),
            UUID.randomUUID().toString(), UUID.randomUUID().toString());
        org.mockito.Mockito.doAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.startsWith("SELECT id FROM svc_care.medical_subject")) {
                throw new org.springframework.dao.DataAccessResourceFailureException("simulated database failure");
            }
            return invocation.callRealMethod();
        }).when(failingJdbc).query(org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Long>>any(),
            org.mockito.ArgumentMatchers.<Object[]>any());
        var verifier = org.mockito.Mockito.mock(com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier.class);
        org.mockito.Mockito.when(verifier.authenticate("bearer")).thenReturn(guardian);
        var service = new com.louiekury.matching.connection.application.CreateConnectionService(
            verifier, new JdbcConnectionStore(failingJdbc),
            org.mockito.Mockito.mock(com.louiekury.matching.connection.application.ConnectionTokenPort.class));
        var error = assertThrows(BusinessException.class,
            () -> tx.execute(status -> service.create("bearer", request.toString(), "rollback-key")));
        assertEquals(com.louiekury.matching.shared.exception.ErrorCode.UPSTREAM_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM connection_idempotency WHERE account_uuid=? AND idempotency_key=?",
            Integer.class, guardian.toString(), "rollback-key"));
    }

}
