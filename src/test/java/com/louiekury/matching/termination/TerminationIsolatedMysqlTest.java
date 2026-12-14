package com.louiekury.matching.termination;

import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.termination.adapter.out.JdbcTerminationStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "I43_ISOLATED_MYSQL_URL", matches = ".+")
class TerminationIsolatedMysqlTest {
    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static JdbcTerminationStore store;

    @BeforeAll static void schema() throws Exception {
        String url = System.getenv("I43_ISOLATED_MYSQL_URL");
        // This fixture creates schemas and tables. It must never target a shared database.
        assertTrue(url.startsWith("jdbc:mysql://127.0.0.1:33387/svc_matching"), "Use the dedicated local test container");
        var ds = new DriverManagerDataSource(url, "root", System.getenv("I43_ISOLATED_MYSQL_PASSWORD"));
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        store = new JdbcTerminationStore(jdbc);
        jdbc.execute("CREATE DATABASE IF NOT EXISTS svc_care");
        jdbc.execute("CREATE DATABASE IF NOT EXISTS svc_clinic");
        jdbc.execute("CREATE TABLE IF NOT EXISTS consultation_request (uuid CHAR(36) PRIMARY KEY, caregiver_uuid CHAR(36), pet_uuid CHAR(36), assigned_vet_uuid CHAR(36), assigned_hospital_uuid CHAR(36), channel VARCHAR(20), status VARCHAR(20)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS active_vet_assignment (vet_uuid CHAR(36) PRIMARY KEY, request_uuid CHAR(36) UNIQUE) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS svc_clinic.veterinarian (uuid CHAR(36) PRIMARY KEY, account_uuid CHAR(36)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS svc_care.consultation (id BIGINT AUTO_INCREMENT PRIMARY KEY, uuid CHAR(36) UNIQUE, request_uuid CHAR(36), caregiver_uuid CHAR(36), pet_uuid CHAR(36), vet_uuid CHAR(36), hospital_uuid CHAR(36), consult_type VARCHAR(20), status VARCHAR(20), completed_at DATETIME(6)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS svc_care.chat_room (uuid CHAR(36) UNIQUE, consultation_id BIGINT UNIQUE, status VARCHAR(20), closed_at DATETIME(6)) ENGINE=InnoDB");
        String ddl = Files.readString(Path.of("src/main/resources/sql/termination-schema.sql")).replaceAll("(?m)^--.*$", "");
        for (String statement : ddl.split(";")) if (!statement.isBlank()) jdbc.execute(statement.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS "));
    }

    private record Fixture(UUID consultation, UUID request, UUID guardian, UUID vetAccount, UUID vet) {}
    private static Fixture fixture(UUID guardian, String channel) {
        UUID consultation = UUID.randomUUID(), request = UUID.randomUUID(), vet = UUID.randomUUID();
        UUID vetAccount = UUID.randomUUID(), hospital = UUID.randomUUID(), pet = UUID.randomUUID();
        jdbc.update("INSERT INTO svc_clinic.veterinarian VALUES (?, ?)", vet.toString(), vetAccount.toString());
        jdbc.update("INSERT INTO consultation_request VALUES (?, ?, ?, ?, ?, ?, 'MATCHED')", request.toString(), guardian.toString(), pet.toString(), vet.toString(), hospital.toString(), channel);
        jdbc.update("INSERT INTO active_vet_assignment VALUES (?, ?)", vet.toString(), request.toString());
        jdbc.update("INSERT INTO svc_care.consultation (uuid, request_uuid, caregiver_uuid, pet_uuid, vet_uuid, hospital_uuid, consult_type, status) VALUES (?, ?, ?, ?, ?, ?, ?, 'READY')", consultation.toString(), request.toString(), guardian.toString(), pet.toString(), vet.toString(), hospital.toString(), channel);
        if (channel.equals("CHAT")) jdbc.update("INSERT INTO svc_care.chat_room (uuid, consultation_id, status) SELECT UUID(), id, 'READY' FROM svc_care.consultation WHERE uuid = ?", consultation.toString());
        return new Fixture(consultation, request, guardian, vetAccount, vet);
    }

    @Test void sameKeyAcrossDifferentConsultationsProducesOneConflict() throws Exception {
        UUID guardian = UUID.randomUUID(); Fixture first = fixture(guardian, "CHAT"), second = fixture(guardian, "CHAT");
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            Callable<Object> one = () -> attempt(start, guardian, first.consultation, "same-key");
            Callable<Object> two = () -> attempt(start, guardian, second.consultation, "same-key");
            var a = pool.submit(one); var b = pool.submit(two); start.countDown();
            Object x = a.get(), y = b.get();
            assertTrue((x instanceof IdempotencyConflictException) ^ (y instanceof IdempotencyConflictException), "exactly one 409; outcomes: " + x + ", " + y);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM termination_idempotency WHERE account_uuid=? AND idempotency_key='same-key'", Integer.class, guardian.toString()));
        } finally { pool.shutdownNow(); }
    }

    private static Object attempt(CountDownLatch start, UUID account, UUID consultation, String key) throws InterruptedException {
        start.await();
        try { return tx.execute(s -> store.terminate(account, consultation, key)); }
        catch (Exception error) { return error; }
    }

    @Test void participantsConcurrentRequestsShareActionAndReleaseOnce() throws Exception {
        Fixture f = fixture(UUID.randomUUID(), "CHAT"); var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            var a = pool.submit(() -> {start.await(); return tx.execute(s -> store.terminate(f.guardian, f.consultation, "guardian-key"));});
            var b = pool.submit(() -> {start.await(); return tx.execute(s -> store.terminate(f.vetAccount, f.consultation, "vet-key"));});
            start.countDown(); var first = a.get(); var second = b.get();
            assertEquals(first.actionId(), second.actionId());
            assertEquals("ACCEPTED", first.status());
            assertTrue(Duration.between(first.requestedAt(), Instant.now()).abs().compareTo(Duration.ofSeconds(30)) < 0, "UTC timestamp");
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM termination_action WHERE consultation_uuid=?", Integer.class, f.consultation.toString()));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM active_vet_assignment WHERE vet_uuid=?", Integer.class, f.vet.toString()));
            assertEquals("CLOSED", jdbc.queryForObject("SELECT r.status FROM svc_care.chat_room r JOIN svc_care.consultation c ON r.consultation_id=c.id WHERE c.uuid=?", String.class, f.consultation.toString()));
            assertNull(jdbc.queryForObject("SELECT completed_at FROM svc_care.consultation WHERE uuid=?", java.sql.Timestamp.class, f.consultation.toString()));
            assertEquals("SUCCEEDED", store.status(f.vetAccount, f.consultation, UUID.fromString(first.actionId())).status());
        } finally { pool.shutdownNow(); }
    }

    @Test void unauthorizedAndVideoFailureDoNotReleaseAssignment() {
        Fixture f = fixture(UUID.randomUUID(), "VIDEO");
        var stranger = assertThrows(BusinessException.class, () -> tx.execute(s -> store.terminate(UUID.randomUUID(), f.consultation, "stranger")));
        assertEquals(ErrorCode.NOT_FOUND, stranger.getErrorCode());
        var unavailable = assertThrows(BusinessException.class, () -> tx.execute(s -> store.terminate(f.guardian, f.consultation, "video")));
        assertEquals(ErrorCode.UPSTREAM_UNAVAILABLE, unavailable.getErrorCode());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM active_vet_assignment WHERE vet_uuid=? AND request_uuid=?", Integer.class, f.vet.toString(), f.request.toString()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM termination_action WHERE consultation_uuid=?", Integer.class, f.consultation.toString()));
    }
    @Test void closedChatPreservesParticipantReadButBlocksWritesAndOutsiders() {
        Fixture f = fixture(UUID.randomUUID(), "CHAT");
        var verifier = org.mockito.Mockito.mock(com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier.class);
        var messages = org.mockito.Mockito.mock(com.louiekury.matching.connection.application.ChatMessageStore.class);
        var service = new com.louiekury.matching.connection.application.ChatMessageService(verifier, jdbc, messages);
        UUID stranger = UUID.randomUUID();
        org.mockito.Mockito.when(verifier.authenticate("guardian")).thenReturn(f.guardian);
        org.mockito.Mockito.when(verifier.authenticate("vet")).thenReturn(f.vetAccount);
        org.mockito.Mockito.when(verifier.authenticate("stranger")).thenReturn(stranger);
        String room = jdbc.queryForObject("SELECT r.uuid FROM svc_care.chat_room r JOIN svc_care.consultation c ON c.id=r.consultation_id WHERE c.uuid=?", String.class, f.consultation.toString());
        var last = new com.louiekury.matching.connection.application.ChatMessage("last", 1L, f.guardian.toString(), "last message", "2026-01-01T00:00:00Z");
        org.mockito.Mockito.when(messages.recent(room, 0)).thenReturn(java.util.List.of(last));
        tx.execute(s -> store.terminate(f.guardian, f.consultation, "end"));
        assertEquals("last message", service.recent("guardian", f.request.toString(), 0).get(0).getText());
        assertEquals("last message", service.recent("vet", f.request.toString(), 0).get(0).getText());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> service.recent("stranger", f.request.toString(), 0)).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class, () -> tx.execute(s -> service.send("guardian", f.request.toString(), "new", "no"))).getErrorCode());
        org.mockito.Mockito.verify(messages, org.mockito.Mockito.never()).send(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test void connectionRecheckAcceptsOpenRoomAndRejectsRoomClosedDuringPreparation() {
        Fixture f = fixture(UUID.randomUUID(), "CHAT");
        String roomId = jdbc.queryForObject("SELECT r.uuid FROM svc_care.chat_room r JOIN svc_care.consultation c ON c.id=r.consultation_id WHERE c.uuid=?", String.class, f.consultation.toString());
        var room = new com.louiekury.matching.connection.application.ConnectionRoom(f.consultation.toString(), roomId, "CHAT");
        var connections = new com.louiekury.matching.connection.adapter.out.JdbcConnectionStore(jdbc);
        assertDoesNotThrow(() -> connections.ensureChatOpen(f.guardian, f.request, room));
        tx.execute(s -> store.terminate(f.vetAccount, f.consultation, "end-before-recheck"));
        assertEquals(ErrorCode.STATE_CONFLICT, assertThrows(BusinessException.class, () -> connections.ensureChatOpen(f.guardian, f.request, room)).getErrorCode());
    }

}
