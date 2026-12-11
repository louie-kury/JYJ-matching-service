package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class MatchingCancellationWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean PlatformTransactionManager transactionManager;
    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID REQUEST = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String PATH = "/api/consultations/" + REQUEST + "/cancellation";
    private static final String AUTH = "Bearer test";

    @BeforeEach void transactions() { when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus()); }
    private MatchingRequest request(String status) {
        Instant now = Instant.now();
        return MatchingRequest.of(REQUEST, OWNER, UUID.randomUUID(), UUID.randomUUID(), "key", "CHAT", false,
            BigDecimal.ONE, BigDecimal.ONE, "symptom", List.of(), status, now, now.plusSeconds(60), null, null);
    }
    private void ownerRequest(String status) {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.of(request(status)));
    }
    @Test void ownerCancelsMatchingRequest() throws Exception {
        ownerRequest("MATCHING");
        when(store.cancel(OWNER, REQUEST)).thenReturn(true);
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
    @Test void cancellingAlreadyCancelledRequestIsIdempotent() throws Exception {
        ownerRequest("CANCELLED");
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
    @Test void matchedRequestIsConflict() throws Exception {
        ownerRequest("MATCHED");
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isConflict());
    }
    @Test void expiredRequestIsConflict() throws Exception {
        ownerRequest("EXPIRED");
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isConflict());
    }
    @Test void missingAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void invalidAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(AUTH)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void otherOwnersRequestIsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OTHER);
        when(store.findForUpdate(OTHER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isNotFound());
    }
    @Test void nonexistentRequestIsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isNotFound());
    }
    @Test void invalidRequestIdIsBadRequest() throws Exception {
        mvc.perform(post("/api/consultations/not-a-uuid/cancellation").header("Authorization", AUTH))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }
    @Test void databaseFailureIsNotReportedAsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenThrow(new DataAccessResourceFailureException("unavailable"));
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isInternalServerError());
    }
    @Test void nonemptyBodyIsRejected() throws Exception {
        mvc.perform(post(PATH).header("Authorization", AUTH).contentType("application/json").content("{\"reason\":\"change of plans\"}"))
            .andExpect(status().isBadRequest());
    }
    @Test void largeBodyIsRejectedWithoutChangingRequest() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        mvc.perform(post(PATH).header("Authorization", AUTH).contentType("application/json").content("x".repeat(2_000_000)))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }
    @Test void unauthenticatedBodyIsRejectedBeforeAnyRequestChange() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(post(PATH).contentType("application/json").content("{}"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }

}
