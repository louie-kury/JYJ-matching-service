package com.louiekury.matching.termination;

import com.louiekury.matching.global.web.exception.GlobalExceptionHandler;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.termination.adapter.in.TerminationController;
import com.louiekury.matching.termination.application.TerminationAcceptance;
import com.louiekury.matching.termination.application.TerminationService;
import com.louiekury.matching.termination.application.TerminationStatus;
import com.louiekury.matching.termination.application.TerminationStore;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TerminationWebTest {
    private final ConsultationRequestVerifier verifier = mock(ConsultationRequestVerifier.class);
    private final TerminationStore store = mock(TerminationStore.class);
    private final UUID guardian = UUID.randomUUID(), vet = UUID.randomUUID();
    private final UUID consultation = UUID.randomUUID(), action = UUID.randomUUID();
    private final Instant requested = Instant.parse("2026-12-14T01:00:00Z");
    private MockMvc mvc;

    @BeforeEach void setup() {
        when(verifier.authenticate("guardian")).thenReturn(guardian);
        when(verifier.authenticate("vet")).thenReturn(vet);
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc = MockMvcBuilders.standaloneSetup(new TerminationController(new TerminationService(verifier, store)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test void bothParticipantsReceiveAcceptedAction() throws Exception {
        var accepted = new TerminationAcceptance(action.toString(), consultation.toString(), "ACCEPTED", requested);
        when(store.terminate(any(), eq(consultation), anyString())).thenReturn(accepted);
        for (String participant : new String[] {"guardian", "vet"}) {
            mvc.perform(post("/api/consultations/{id}/termination", consultation)
                    .header("Authorization", participant).header("Idempotency-Key", "request-1"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.actionId").value(action.toString()))
                .andExpect(jsonPath("$.data.consultationId").value(consultation.toString()))
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));
        }
        verify(store).terminate(guardian, consultation, "request-1");
        verify(store).terminate(vet, consultation, "request-1");
    }

    @Test void missingAuthenticationDoesNotReachStore() throws Exception {
        mvc.perform(post("/api/consultations/{id}/termination", consultation).header("Idempotency-Key", "k"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        verifyNoInteractions(store);
    }

    @Test void invalidConsultationIdDoesNotReachStore() throws Exception {
        mvc.perform(post("/api/consultations/not-a-uuid/termination")
                .header("Authorization", "guardian").header("Idempotency-Key", "k"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(store);
    }

    @Test void invalidKeysAreRejectedBeforeStorage() throws Exception {
        for (String key : new String[] {"", " ", "a".repeat(129), "한글"}) {
            mvc.perform(post("/api/consultations/{id}/termination", consultation)
                    .header("Authorization", "guardian").header("Idempotency-Key", key))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        mvc.perform(post("/api/consultations/{id}/termination", consultation).header("Authorization", "guardian"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }

    @Test void nonEmptyBodyIsRejected() throws Exception {
        mvc.perform(post("/api/consultations/{id}/termination", consultation)
                .header("Authorization", "guardian").header("Idempotency-Key", "k")
                .contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(store);
    }

    @Test void unauthorizedAndMissingConsultationsBothReturnNotFound() throws Exception {
        when(store.terminate(eq(guardian), any(), eq("k")))
            .thenThrow(new BusinessException(ErrorCode.NOT_FOUND));
        for (UUID id : new UUID[] {consultation, UUID.randomUUID()}) {
            mvc.perform(post("/api/consultations/{id}/termination", id)
                    .header("Authorization", "guardian").header("Idempotency-Key", "k"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
    }

    @Test void statusShowsFailureInsteadOfClaimingTerminationSucceeded() throws Exception {
        when(store.status(guardian, consultation, action)).thenReturn(new TerminationStatus(
            action.toString(), consultation.toString(), "FAILED", requested, requested.plusSeconds(10), "UPSTREAM_UNAVAILABLE"));
        mvc.perform(get("/api/consultations/{id}/termination-actions/{action}", consultation, action)
                .header("Authorization", "guardian"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("FAILED"))
            .andExpect(jsonPath("$.data.failureCode").value("UPSTREAM_UNAVAILABLE"));
    }

    @Test void wrongActionAndOtherUsersAreNotFound() throws Exception {
        when(store.status(any(), eq(consultation), any())).thenThrow(new BusinessException(ErrorCode.NOT_FOUND));
        mvc.perform(get("/api/consultations/{id}/termination-actions/{action}", consultation, action)
                .header("Authorization", "vet"))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test void unavailableStorageDoesNotReturnAccepted() throws Exception {
        when(store.terminate(guardian, consultation, "k"))
            .thenThrow(new DataAccessResourceFailureException("private database details"));
        mvc.perform(post("/api/consultations/{id}/termination", consultation)
                .header("Authorization", "guardian").header("Idempotency-Key", "k"))
            .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private database details"))));
    }
}
