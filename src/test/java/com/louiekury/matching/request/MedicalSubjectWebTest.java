package com.louiekury.matching.request;

import java.util.List;
import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@AutoConfigureMockMvc
class MedicalSubjectWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean ConsultationRequestVerifier verifier;

    @Test void returnsSubjectIdsAndNames() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of(
            new MedicalSubjectResult("11111111-1111-4111-8111-111111111111", "내과")));
        mvc.perform(get("/api/medical-subjects").header("Authorization", "Bearer token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].medicalSubjectId").value("11111111-1111-4111-8111-111111111111"))
            .andExpect(jsonPath("$.data[0].name").value("내과"));
    }

    @Test void authenticationFailureIsRejected() throws Exception {
        org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED)).when(verifier).authenticate(null);
        mvc.perform(get("/api/medical-subjects")).andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test void emptyListIsReturnedAsArray() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());
        mvc.perform(get("/api/medical-subjects").header("Authorization", "Bearer token"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
    }
}
