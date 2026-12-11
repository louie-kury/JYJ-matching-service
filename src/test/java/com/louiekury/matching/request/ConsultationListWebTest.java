package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.ConsultationListStore;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class ConsultationListWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationListStore listStore;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean PlatformTransactionManager transactionManager;
    final String auth = "Bearer test";
    @BeforeEach void setup() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(verifier.authenticate(auth)).thenReturn(UUID.fromString("11111111-1111-4111-8111-111111111111"));
    }
    @Test void missingAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get("/api/consultations")).andExpect(status().isUnauthorized());
        verifyNoInteractions(listStore);
    }
    @Test void invalidAuthenticationIsUnauthorized() throws Exception {
        when(verifier.authenticate(auth)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get("/api/consultations").header("Authorization", auth)).andExpect(status().isUnauthorized());
        verifyNoInteractions(listStore);
    }
    @Test void invalidPetIdIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("petId", "invalid"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(listStore);
    }
    @Test void invalidStatusIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("status", "INVALID"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(listStore);
    }
    @Test void negativePageIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("page", "-1"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(listStore);
    }
    @Test void zeroSizeIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("size", "0"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(listStore);
    }
    @Test void oversizedPageIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("size", "101"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(listStore);
    }
    @Test void corruptStoredDataIsServerErrorRatherThanInvalidRequest() throws Exception {
        when(listStore.find(any(), any(), any(), anyInt(), anyInt()))
            .thenThrow(new IllegalArgumentException("invalid stored data"));
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isInternalServerError());
    }

}
