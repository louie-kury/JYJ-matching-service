package com.louiekury.matching.request;

import com.louiekury.matching.offer.VeterinarianOfferService;
import com.louiekury.matching.request.adapter.in.web.dto.response.AssignmentReleaseResponse;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class AssignmentReleaseWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean PlatformTransactionManager transactionManager;
    @MockitoBean VeterinarianOfferService offers;

    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID REQUEST = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String PATH = "/api/consultations/" + REQUEST + "/assignment-release";
    private static final String AUTH = "Bearer test";

    @Test void missingAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
        verifyNoInteractions(offers);
    }

    @Test void emptyBodyReleasesAssignmentForVerifiedAccount() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(offers.release(OWNER, REQUEST)).thenReturn(AssignmentReleaseResponse.released(REQUEST));
        mvc.perform(post(PATH).header("Authorization", AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.status").value("RELEASED"));
        verify(offers).release(OWNER, REQUEST);
    }

    @Test void requestBodyIsRejected() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        mvc.perform(post(PATH).header("Authorization", AUTH).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(offers);
    }

    @Test void unknownRequestIsNotFound() throws Exception {
        when(verifier.authenticate(AUTH)).thenReturn(OWNER);
        when(offers.release(OWNER, REQUEST)).thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "매칭 요청을 찾을 수 없습니다."));
        mvc.perform(post(PATH).header("Authorization", AUTH)).andExpect(status().isNotFound());
    }
}
