package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class MatchingStatusStreamWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;
    @MockitoBean PlatformTransactionManager transactionManager;
    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OTHER = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID REQUEST = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID VET = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID HOSPITAL = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final String PATH = "/api/consultations/" + REQUEST + "/stream";
    private String token;
    private String auth;

    @BeforeEach void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        token = jwt(Instant.now().plusSeconds(30).getEpochSecond());
        auth = "Bearer " + token;
    }

    private static String jwt(long expiresAt) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
            + encoder.encodeToString(("{\"exp\":" + expiresAt + "}").getBytes(StandardCharsets.UTF_8)) + ".c2ln";
    }

    private MatchingRequest request(String state) {
        Instant now = Instant.now();
        boolean matched = state.equals("MATCHED");
        return MatchingRequest.of(REQUEST, OWNER, UUID.randomUUID(), UUID.randomUUID(), "key", "CHAT", false,
            BigDecimal.ONE, BigDecimal.ONE, null, List.of(), state, now, now.plusSeconds(60),
            matched ? VET.toString() : null, matched ? HOSPITAL.toString() : null);
    }

    @Test void missingAuthorizationIsRejectedBeforeQuery() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get(PATH).accept("text/event-stream")).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }

    @Test void otherOwnerCannotSubscribe() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OTHER);
        when(store.findForStream(OTHER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isNotFound());
    }

    @Test void missingRequestIsAlsoNotFound() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.empty());
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isNotFound());
    }

    @Test void malformedRequestIdIsBadRequest() throws Exception {
        mvc.perform(get("/api/consultations/not-a-uuid/stream").header("Authorization", auth))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }

    @Test void terminalStateIsSentImmediatelyAsEventStream() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.of(request("CANCELLED")));
        MvcResult result = mvc.perform(get(PATH).header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/event-stream"))
            .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("event:status"), body);
        assertTrue(body.contains("\"requestId\":\"" + REQUEST + "\""), body);
        assertTrue(body.contains("\"status\":\"CANCELLED\""), body);
    }

    @Test void stateChangedAfterInitialSnapshotIsDelivered() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST))
            .thenReturn(Optional.of(request("MATCHING")), Optional.of(request("MATCHED")));
        MvcResult result = mvc.perform(get(PATH).header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isOk()).andReturn();
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        String body = result.getResponse().getContentAsString();
        while (!body.contains("\"status\":\"MATCHED\"") && System.nanoTime() < deadline) {
            Thread.sleep(50);
            body = result.getResponse().getContentAsString();
        }
        assertTrue(body.contains("\"status\":\"MATCHING\""), body);
        assertTrue(body.contains("\"status\":\"MATCHED\""), body);
        assertTrue(body.indexOf("\"status\":\"MATCHING\"") < body.indexOf("\"status\":\"MATCHED\""), body);
    }
    @Test void expiredAccessTokenCannotOpenStream() throws Exception {
        String expired = "Bearer " + jwt(Instant.now().minusSeconds(1).getEpochSecond());
        when(verifier.authenticate(expired)).thenReturn(OWNER);
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", expired)
                .header("X-Internal-Token", token))
            .andExpect(status().isUnauthorized());
    }

    @Test void expiredInternalTokenCannotOpenStream() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth)
                .header("X-Internal-Token", jwt(Instant.now().minusSeconds(1).getEpochSecond())))
            .andExpect(status().isUnauthorized());
    }

    @Test void completedStreamsReleaseCapacityForLaterRequests() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.of(request("EXPIRED")));
        for (int i = 0; i < 40; i++) {
            MvcResult result = mvc.perform(get(PATH).accept("text/event-stream")
                    .header("Authorization", auth).header("X-Internal-Token", token))
                .andExpect(status().isOk()).andReturn();
            assertTrue(result.getResponse().getContentAsString().contains("\"status\":\"EXPIRED\""));
        }
    }

    private MatchingRequest invalidMatched(UUID veterinarian, UUID hospital) {
        Instant now = Instant.now();
        return MatchingRequest.of(REQUEST, OWNER, UUID.randomUUID(), UUID.randomUUID(), "key", "CHAT", false,
            BigDecimal.ONE, BigDecimal.ONE, null, List.of(), "MATCHED", now, now.plusSeconds(60),
            veterinarian == null ? null : veterinarian.toString(), hospital == null ? null : hospital.toString());
    }

    @Test void initialMatchedWithoutVeterinarianReturnsJson500() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.of(invalidMatched(null, HOSPITAL)));
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isInternalServerError()).andExpect(content().contentTypeCompatibleWith("application/json"));
    }

    @Test void initialMatchedWithoutHospitalReturnsJson500() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.of(invalidMatched(VET, null)));
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isInternalServerError()).andExpect(content().contentTypeCompatibleWith("application/json"));
    }

    @Test void initialUnknownStatusReturnsJson500() throws Exception {
        when(verifier.authenticate(auth)).thenReturn(OWNER);
        when(store.findForStream(OWNER, REQUEST)).thenReturn(Optional.of(request("UNSUPPORTED")));
        mvc.perform(get(PATH).accept("text/event-stream").header("Authorization", auth).header("X-Internal-Token", token))
            .andExpect(status().isInternalServerError()).andExpect(content().contentTypeCompatibleWith("application/json"));
    }

}
