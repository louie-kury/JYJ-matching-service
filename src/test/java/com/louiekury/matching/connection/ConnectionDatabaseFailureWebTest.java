package com.louiekury.matching.connection;

import com.louiekury.matching.connection.adapter.in.ChatMessageController;
import com.louiekury.matching.connection.adapter.in.ConnectionController;
import com.louiekury.matching.connection.application.ChatMessageService;
import com.louiekury.matching.connection.application.ChatMessageStore;
import com.louiekury.matching.connection.application.ConnectionStore;
import com.louiekury.matching.connection.application.ConnectionTokenPort;
import com.louiekury.matching.connection.application.CreateConnectionService;
import com.louiekury.matching.global.web.exception.GlobalExceptionHandler;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ConnectionDatabaseFailureWebTest {
    @Test void connectionDatabaseFailureReturns503() throws Exception {
        var verifier = mock(ConsultationRequestVerifier.class);
        var store = mock(ConnectionStore.class);
        var tokens = mock(ConnectionTokenPort.class);
        UUID account = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        when(verifier.authenticate("Bearer token")).thenReturn(account);
        when(store.createOrGet(account, request, "key"))
            .thenThrow(new DataAccessResourceFailureException("private database details"));
        var mvc = MockMvcBuilders.standaloneSetup(new ConnectionController(new CreateConnectionService(verifier, store, tokens)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/api/consultations/{requestId}/connections", request)
                .header("Authorization", "Bearer token").header("Idempotency-Key", "key"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"));
        verifyNoInteractions(tokens);
    }

    @Test void messageAuthorizationDatabaseFailureReturns503() throws Exception {
        var verifier = mock(ConsultationRequestVerifier.class);
        var jdbc = mock(JdbcTemplate.class);
        var messages = mock(ChatMessageStore.class);
        UUID request = UUID.randomUUID();
        when(verifier.authenticate("Bearer token")).thenReturn(UUID.randomUUID());
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<String>>any(), any(), any(), any()))
            .thenThrow(new DataAccessResourceFailureException("private database details"));
        var mvc = MockMvcBuilders.standaloneSetup(new ChatMessageController(new ChatMessageService(verifier, jdbc, messages)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(get("/api/consultations/{requestId}/messages", request).header("Authorization", "Bearer token"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"));
        verifyNoInteractions(messages);
    }
    @Test void connectionTransactionStartFailureReturns503() throws Exception {
        var verifier = mock(ConsultationRequestVerifier.class);
        var store = mock(ConnectionStore.class);
        var tokens = mock(ConnectionTokenPort.class);
        UUID account = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        when(verifier.authenticate("Bearer token")).thenReturn(account);
        when(store.createOrGet(account, request, "key"))
            .thenThrow(new org.springframework.transaction.CannotCreateTransactionException("connection unavailable"));
        var mvc = MockMvcBuilders.standaloneSetup(new ConnectionController(new CreateConnectionService(verifier, store, tokens)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/api/consultations/{requestId}/connections", request)
                .header("Authorization", "Bearer token").header("Idempotency-Key", "key"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"));
        verifyNoInteractions(tokens);
    }

}
