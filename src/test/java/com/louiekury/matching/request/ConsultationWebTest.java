package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.dao.DataAccessResourceFailureException;
import com.louiekury.matching.request.application.exception.IdempotencyConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class ConsultationWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore store;
    @MockitoBean ConsultationRequestVerifier verifier;

    private static final UUID PET = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SUBJECT = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID OWNER = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID REQUEST = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String BODY = """
        {"petId":"11111111-1111-4111-8111-111111111111",
         "medicalSubjectId":"22222222-2222-4222-8222-222222222222",
         "isEmergency":false,"channel":"CHAT","symptom":"상담 요청",
         "location":{"latitude":37.5,"longitude":127.0}}
        """;

    @BeforeEach void subjectExistsByDefault() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(SUBJECT.toString()))).thenReturn(1);
    }

    @Test void unknownSubjectIsRejectedWithoutSaving() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(SUBJECT.toString()))).thenReturn(0);
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
            .contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(store);
    }

    @Test void subjectDatabaseFailureDoesNotSaveOrAppearAsInvalidSubject() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(SUBJECT.toString()))).thenThrow(new DataAccessResourceFailureException("test database unavailable"));
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
            .contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"));
        verifyNoInteractions(store);
    }

    @Test void validVerifiedRequestReturnsRequestId() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        var now = Instant.parse("2026-12-07T00:00:00Z");
        when(store.createOrGet(any())).thenAnswer(inv -> {
            var input = (com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput) inv.getArgument(0);
            org.junit.jupiter.api.Assertions.assertEquals(OWNER, input.getCaregiverId());
            org.junit.jupiter.api.Assertions.assertEquals(PET, input.getPetId());
            org.junit.jupiter.api.Assertions.assertFalse(input.isEmergency());
            org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("37.5"), input.getLatitude());
            org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("127.0"), input.getLongitude());
            return MatchingRequest.of(REQUEST, OWNER, PET, SUBJECT, "key", "CHAT", false,
                new BigDecimal("37.5"), new BigDecimal("127.0"), "상담 요청", List.of(), "MATCHING", now, now.plusSeconds(60), null, null);
        });
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()))
            .andExpect(jsonPath("$.data.consultationId").doesNotExist()).andExpect(jsonPath("$.data.status").value("MATCHING"));
        verify(store).createOrGet(any());
    }

    @Test void omittedSubjectMatchesEveryDepartmentAndDistancePreference() throws Exception {
        UUID allSubjects = UUID.fromString("55555555-5555-4555-8555-555555555555");
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq("전체"))).thenReturn(List.of(allSubjects.toString()));
        when(verifier.verify(eq("Bearer token"), eq(PET), isNull())).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        var now = Instant.parse("2026-12-07T00:00:00Z");
        when(store.createOrGet(any())).thenAnswer(inv -> {
            var input = (com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput) inv.getArgument(0);
            org.junit.jupiter.api.Assertions.assertEquals(allSubjects, input.getMedicalSubjectId());
            org.junit.jupiter.api.Assertions.assertNull(input.getPreference());
            return MatchingRequest.of(REQUEST, OWNER, PET, allSubjects, "key", "CHAT", false,
                new BigDecimal("37.5"), new BigDecimal("127.0"), "상담 요청", List.of(), "MATCHING", now, now.plusSeconds(60), null, null);
        });
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("\"medicalSubjectId\":\"22222222-2222-4222-8222-222222222222\",", "")))
            .andExpect(status().isCreated());
        verify(store).createOrGet(any());
    }

    @Test void ratingPreferenceIsStoredWhenChosen() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        var now = Instant.parse("2026-12-07T00:00:00Z");
        when(store.createOrGet(any())).thenAnswer(inv -> {
            var input = (com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput) inv.getArgument(0);
            org.junit.jupiter.api.Assertions.assertEquals("RATING", input.getPreference());
            return MatchingRequest.of(REQUEST, OWNER, PET, SUBJECT, "key", "CHAT", false,
                new BigDecimal("37.5"), new BigDecimal("127.0"), "상담 요청", List.of(), "MATCHING", now, now.plusSeconds(60), null, null);
        });
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("\"symptom\":\"상담 요청\"", "\"symptom\":\"상담 요청\",\"preference\":\"RATING\"")))
            .andExpect(status().isCreated());
    }

    @Test void memoIsRequiredWhenSymptomCatalogIsEmpty() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        when(jdbc.queryForObject(eq("SELECT COUNT(*) FROM svc_care.symptom"), eq(Integer.class))).thenReturn(0);
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY.replace(",\"symptom\":\"상담 요청\"", "")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(store);
    }

    @Test void emergencyTrueAndNestedLocationReachStore() throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        var now = Instant.parse("2026-12-07T00:00:00Z");
        when(store.createOrGet(any())).thenAnswer(inv -> {
            var input = (com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput) inv.getArgument(0);
            org.junit.jupiter.api.Assertions.assertTrue(input.isEmergency());
            org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("37.5"), input.getLatitude());
            org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("127.0"), input.getLongitude());
            return MatchingRequest.of(REQUEST, OWNER, PET, SUBJECT, "key", "CHAT", true,
                new BigDecimal("37.5"), new BigDecimal("127.0"), "상담 요청", List.of(), "MATCHING", now, now.plusSeconds(60), null, null);
        });
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("\"isEmergency\":false", "\"isEmergency\":true")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.requestId").value(REQUEST.toString()));
        verify(store).createOrGet(any());
    }
    @Test void emptyObjectIsRejected() throws Exception { rejected("{}"); }
    @Test void missingLocationIsRejected() throws Exception { rejected(BODY.replace("\"location\":{\"latitude\":37.5,\"longitude\":127.0}", "\"location\":null")); }
    @Test void missingLatitudeIsRejected() throws Exception { rejected(BODY.replace("\"latitude\":37.5,", "")); }

    @Test void missingAuthorizationDoesNotStore() throws Exception {
        mvc.perform(post("/api/consultations").header("Idempotency-Key", "key").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store, verifier);
    }
    @Test void forgedIdentityHeaderIsNotAuthentication() throws Exception {
        mvc.perform(post("/api/consultations").header("X-Account-Id", OWNER.toString()).header("Idempotency-Key", "key").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(store, verifier);
    }
    @Test void missingIdempotencyKeyDoesNotStore() throws Exception {
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store, verifier);
    }
    @Test void stringEmergencyIsRejected() throws Exception {
        rejected(BODY.replace("\"isEmergency\":false", "\"isEmergency\":\"false\""));
    }
    @Test void numericOneEmergencyIsRejected() throws Exception {
        rejected(BODY.replace("\"isEmergency\":false", "\"isEmergency\":1"));
    }
    @Test void numericZeroEmergencyIsRejected() throws Exception {
        rejected(BODY.replace("\"isEmergency\":false", "\"isEmergency\":0"));
    }
    @Test void fractionalEmergencyIsRejected() throws Exception {
        rejected(BODY.replace("\"isEmergency\":false", "\"isEmergency\":1.5"));
    }
    @Test void stringLatitudeIsRejected() throws Exception {
        rejected(BODY.replace("\"latitude\":37.5", "\"latitude\":\"37.5\""));
    }
    @Test void stringLongitudeIsRejected() throws Exception {
        rejected(BODY.replace("\"longitude\":127.0", "\"longitude\":\"127.0\""));
    }

    @Test void omittedMediaIdsAreAccepted() throws Exception { acceptsMediaInput(BODY); }
    @Test void nullMediaIdsAreAccepted() throws Exception {
        acceptsMediaInput(BODY.replace("\"channel\":\"CHAT\"", "\"mediaIds\":null,\"channel\":\"CHAT\""));
    }
    @Test void emptyMediaIdsAreAccepted() throws Exception {
        acceptsMediaInput(BODY.replace("\"channel\":\"CHAT\"", "\"mediaIds\":[],\"channel\":\"CHAT\""));
    }
    private void acceptsMediaInput(String body) throws Exception {
        when(verifier.verify("Bearer token", PET, SUBJECT)).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        var now = Instant.parse("2026-12-07T00:00:00Z");
        when(store.createOrGet(any())).thenReturn(MatchingRequest.of(REQUEST, OWNER, PET, SUBJECT, "key", "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "상담 요청", List.of(), "MATCHING", now, now.plusSeconds(60), null, null));
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
            .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        verify(store).createOrGet(any());
    }
    @Test void invalidLatitudeIsRejected() throws Exception { rejected(BODY.replace("37.5", "90.000001")); }
    @Test void excessiveCoordinatePrecisionIsRejected() throws Exception { rejected(BODY.replace("37.5", "37.1234567")); }
    @Test void missingEmergencyFlagIsRejected() throws Exception { rejected(BODY.replace("\"isEmergency\":false,", "")); }
    @Test void invalidChannelIsRejected() throws Exception { rejected(BODY.replace("CHAT", "PHONE")); }
    @Test void imageWithoutVerificationIsRejected() throws Exception {
        rejected(BODY.replace("\"channel\":\"CHAT\"", "\"mediaIds\":[\"55555555-5555-4555-8555-555555555555\"],\"channel\":\"CHAT\""));
    }
    @Test void sameKeyWithDifferentInputReturnsConflict() throws Exception {
        when(verifier.verify(anyString(), eq(PET), eq(SUBJECT))).thenReturn(new com.louiekury.matching.request.application.port.out.dto.VerifiedPet(OWNER, "루이"));
        when(store.createOrGet(any())).thenThrow(new IdempotencyConflictException());
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict());
    }
    private void rejected(String body) throws Exception {
        mvc.perform(post("/api/consultations").header("Authorization", "Bearer token").header("Idempotency-Key", "key")
            .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(store, verifier);
    }
}
