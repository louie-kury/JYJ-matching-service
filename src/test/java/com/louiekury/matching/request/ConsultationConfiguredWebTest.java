package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
    "MATCHING_AUTH_INTERNAL_TOKEN_SECRET=test-only-secret-0123456789abcdef",
    "MATCHING_GATEWAY_BASE_URL=https://example.invalid"
})
@AutoConfigureMockMvc
class ConsultationConfiguredWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean PlatformTransactionManager transactionManager;
    @BeforeEach void transactions() { when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus()); }

    @Test void missingGatewayAuthenticationIsUnauthorizedAndDoesNotSave() throws Exception {
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"petId":"11111111-1111-4111-8111-111111111111",
                 "medicalSubjectId":"22222222-2222-4222-8222-222222222222", "isEmergency":false,
                 "channel":"CHAT","location":{"latitude":37.5,"longitude":127.0}}
                """))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void statusWithoutGatewayAuthenticationIsUnauthorized() throws Exception {
        mvc.perform(get("/api/consultations/33333333-3333-4333-8333-333333333333/matching")
            .header("Authorization", "Bearer token"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }
    @Test void statusWithoutBearerIsUnauthorized() throws Exception {
        mvc.perform(get("/api/consultations/33333333-3333-4333-8333-333333333333/matching"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }

}
