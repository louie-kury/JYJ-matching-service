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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class MatchingStatusWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean PlatformTransactionManager transactionManager;
    @BeforeEach void transactions() { when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus()); }
    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID REQUEST = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID VET = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID HOSPITAL = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final String PATH = "/api/consultations/" + REQUEST + "/matching";
    private static final String AUTH = "Bearer test";

    private MatchingRequest request(String status, UUID vet, UUID hospital) {
        Instant now = Instant.now();
        return MatchingRequest.of(REQUEST, OWNER, UUID.randomUUID(), UUID.randomUUID(), "key", "CHAT", false,
            BigDecimal.ONE, BigDecimal.ONE, "symptom", List.of(), status, now, now.plusSeconds(60),
            vet == null ? null : vet.toString(), hospital == null ? null : hospital.toString());
    }
    @Test void ownerCanReadOwnMatchingRequest() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.of(request("MATCHING", null, null)));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.status").value("MATCHING"))
            .andExpect(jsonPath("$.data.veterinarianId").doesNotExist())
            .andExpect(jsonPath("$.data.hospitalId").doesNotExist());
        verify(store).findForUpdate(OWNER, REQUEST);
    }
    @Test void matchedResponseContainsAssignedIdentifiers() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.of(request("MATCHED", VET, HOSPITAL)));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("MATCHED"))
            .andExpect(jsonPath("$.data.veterinarianId").value(VET.toString()))
            .andExpect(jsonPath("$.data.hospitalId").value(HOSPITAL.toString()));
    }
    @Test void otherOwnersRequestIsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OTHER);
        when(store.findForUpdate(OTHER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isNotFound());
        verify(store).findForUpdate(OTHER, REQUEST);
    }
    @Test void nonexistentRequestIsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isNotFound());
    }
    @Test void missingAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void invalidAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(AUTH)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void invalidRequestIdIsBadRequest() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        mvc.perform(get("/api/consultations/not-a-uuid/matching").header("Authorization", AUTH))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }
    @Test void databaseFailureIsNotReportedAsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenThrow(new DataAccessResourceFailureException("unavailable"));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isInternalServerError());
    }
    @Test void expiredRequestReturnsUpdatedStatus() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.of(request("MATCHING", null, null)));
        when(store.expire(REQUEST)).thenReturn(true);
        when(store.find(OWNER, REQUEST)).thenReturn(Optional.of(request("EXPIRED", null, null)));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("EXPIRED"));
    }
    @Test void cancelledRequestRemainsCancelled() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(store.findForUpdate(OWNER, REQUEST)).thenReturn(Optional.of(request("CANCELLED", null, null)));
        mvc.perform(get(PATH).header("Authorization", AUTH)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        verify(store, never()).expire(REQUEST);
    }

}
