package com.louiekury.matching.request;

import com.louiekury.matching.offer.VeterinarianOfferController;
import com.louiekury.matching.offer.VeterinarianOfferService;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VeterinarianOfferController.class)
@Import(VeterinarianOfferService.class)
class VeterinarianOfferNotFoundWebTest {
    private static final String PATH = "/api/veterinarians/me/matching-offers";
    private static final String AUTH = "Bearer token";
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID OFFER = UUID.randomUUID();
    private static final UUID VET = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean JdbcTemplate jdbc;

    @Test void missingVeterinarianReturnsVeterinarianMessage() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(ACCOUNT);
        mvc.perform(get(PATH).header("Authorization", AUTH))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"))
            .andExpect(jsonPath("$.message").value("수의사 정보를 찾을 수 없습니다."));
    }

    @Test void missingOfferReturnsOfferMessage() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(ACCOUNT);
        when(jdbc.query(contains("FROM svc_clinic.veterinarian"), any(RowMapper.class), anyString()))
            .thenReturn(List.of(VET.toString()));
        mvc.perform(post(PATH + "/" + OFFER + "/acceptance").header("Authorization", AUTH))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"))
            .andExpect(jsonPath("$.message").value("매칭 제안을 찾을 수 없습니다."));
    }
}
