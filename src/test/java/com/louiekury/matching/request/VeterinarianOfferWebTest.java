package com.louiekury.matching.request;

import com.louiekury.matching.offer.VeterinarianOfferController;
import com.louiekury.matching.offer.VeterinarianOfferService;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VeterinarianOfferController.class)
class                                                                                  VeterinarianOfferWebTest {
    private static final String PATH = "/api/veterinarians/me/matching-offers";
    private static final String AUTH = "Bearer token";
    private static final UUID ACCOUNT = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OFFER = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID REQUEST = UUID.fromString("33333333-3333-4333-8333-333333333333");

    @Autowired MockMvc mvc;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean VeterinarianOfferService service;

    @Test void unauthenticatedOfferListDoesNotCallService() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void unauthenticatedAcceptanceDoesNotCallService() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(post(PATH + "/" + OFFER + "/acceptance")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void authenticatedOfferListUsesVerifiedAccount() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(ACCOUNT);
        when(service.list(ACCOUNT)).thenReturn(List.of());
        mvc.perform(get(PATH).header("Authorization", AUTH))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(service).list(ACCOUNT);
    }

    @Test void invalidOfferIdDoesNotChangeState() throws Exception {
        mvc.perform(post(PATH + "/invalid/acceptance").header("Authorization", AUTH))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test void acceptedOfferReturnsMatchForVerifiedAccount() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(ACCOUNT);
        when(service.accept(ACCOUNT, OFFER)).thenReturn(
            new VeterinarianOfferController.AcceptanceResponse(OFFER, REQUEST, "MATCHED"));
        mvc.perform(post(PATH + "/" + OFFER + "/acceptance").header("Authorization", AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.offerId").value(OFFER.toString()))
            .andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.status").value("MATCHED"));
        verify(service).accept(ACCOUNT, OFFER);
    }

    @Test void invalidOrExpiredOfferIsConflict() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(ACCOUNT);
        when(service.accept(ACCOUNT, OFFER)).thenThrow(new BusinessException(ErrorCode.STATE_CONFLICT));
        mvc.perform(post(PATH + "/" + OFFER + "/acceptance").header("Authorization", AUTH))
            .andExpect(status().isConflict());
    }
}
