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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class ConsultationDetailWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;
    private final UUID owner = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private final UUID other = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private final UUID pet = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private final UUID subject = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private final UUID request = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private final Instant requested = Instant.parse("2026-12-07T00:00:00Z");

    @Test void ownerSeesSavedRequestData() throws Exception {
        when(verifier.authenticate("Bearer owner")).thenReturn(owner);
        when(store.findForDetail(owner, request)).thenReturn(Optional.of(MatchingRequest.of(request, owner, pet, subject,
            "private-key", "CHAT", true, new BigDecimal("37.5"), new BigDecimal("127.0"), "아파요", List.of(),
            "MATCHING", requested, requested.plusSeconds(60), null, null)));
        mvc.perform(get("/api/consultations/{id}", request).header("Authorization", "Bearer owner"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(request.toString()))
            .andExpect(jsonPath("$.data.petId").value(pet.toString()))
            .andExpect(jsonPath("$.data.medicalSubjectId").value(subject.toString()))
            .andExpect(jsonPath("$.data.channel").value("CHAT"))
            .andExpect(jsonPath("$.data.emergency").value(true))
            .andExpect(jsonPath("$.data.symptom").value("아파요"))
            .andExpect(jsonPath("$.data.status").value("MATCHING"))
            .andExpect(jsonPath("$.data.requestedAt").value(requested.toString()))
            .andExpect(jsonPath("$.data.expiresAt").value(requested.plusSeconds(60).toString()))
            .andExpect(jsonPath("$.data.caregiverId").doesNotExist())
            .andExpect(jsonPath("$.data.idempotencyKey").doesNotExist());
        verify(store).findForDetail(owner, request);
    }

    @Test void unauthenticatedRequestCannotReadAnything() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get("/api/consultations/{id}", request)).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }

    @Test void invalidIdReturnsBadRequestAfterAuthentication() throws Exception {
        when(verifier.authenticate("Bearer owner")).thenReturn(owner);
        mvc.perform(get("/api/consultations/not-a-uuid").header("Authorization", "Bearer owner"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }

    @Test void otherOwnersRequestAndMissingRequestAreIndistinguishable() throws Exception {
        UUID missing = UUID.fromString("66666666-6666-4666-8666-666666666666");
        when(verifier.authenticate("Bearer other")).thenReturn(other);
        when(store.findForDetail(other, request)).thenReturn(Optional.empty());
        when(store.findForDetail(other, missing)).thenReturn(Optional.empty());
        var inaccessible = mvc.perform(get("/api/consultations/{id}", request).header("Authorization", "Bearer other"))
            .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        var absent = mvc.perform(get("/api/consultations/{id}", missing).header("Authorization", "Bearer other"))
            .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(absent, inaccessible);
    }
}
