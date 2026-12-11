package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.service.MatchingRequestService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "MATCHING_DB_INTEGRATION", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
@AutoConfigureMockMvc
class ConsultationDetailIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired MatchingRequestService requests;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ConsultationRequestVerifier verifier;
    final UUID owner = UUID.randomUUID();
    final String auth = "Bearer test";

    @BeforeEach void auth() { when(verifier.authenticate(auth)).thenReturn(owner); }
    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", owner.toString());
        jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", owner.toString());
    }
    MatchingRequest create() {
        return requests.create(MatchingRequestInput.of(owner, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID().toString(),
            "CHAT", false, new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of()));
    }
    void expectStatus(UUID request, String expected) throws Exception {
        mvc.perform(get("/api/consultations/{id}", request).header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value(expected));
    }
    String storedStatus(UUID request) {
        return jdbc.queryForObject("SELECT status FROM consultation_request WHERE uuid = ?", String.class, request.toString());
    }
    @Test void beforeDeadlineRemainsMatching() throws Exception {
        MatchingRequest request = create();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) + INTERVAL 1 MINUTE WHERE uuid = ?", request.getId().toString());
        expectStatus(request.getId(), "MATCHING");
        assertEquals("MATCHING", storedStatus(request.getId()));
    }
    @Test void dueAtDatabaseTimeIsReportedExpiredWithoutUpdatingStoredState() throws Exception {
        MatchingRequest request = create();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) WHERE uuid = ?", request.getId().toString());
        expectStatus(request.getId(), "EXPIRED");
        assertEquals("MATCHING", storedStatus(request.getId()));
    }
    @Test void overdueRequestIsReportedExpiredWithoutUpdatingStoredState() throws Exception {
        MatchingRequest request = create();
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", request.getId().toString());
        expectStatus(request.getId(), "EXPIRED");
        assertEquals("MATCHING", storedStatus(request.getId()));
    }
    @Test void overdueCancelledRequestRemainsCancelled() throws Exception {
        MatchingRequest request = create();
        requests.cancel(owner, request.getId());
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", request.getId().toString());
        expectStatus(request.getId(), "CANCELLED");
        assertEquals("CANCELLED", storedStatus(request.getId()));
    }
    @Test void overdueMatchedRequestRemainsMatched() throws Exception {
        MatchingRequest request = create();
        requests.assign(request.getId(), UUID.randomUUID(), UUID.randomUUID());
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", request.getId().toString());
        expectStatus(request.getId(), "MATCHED");
        assertEquals("MATCHED", storedStatus(request.getId()));
    }

    @Test void detailReturnsPersistedRequestFieldsAndAssignment() throws Exception {
        MatchingRequest request = create();
        UUID veterinarian = UUID.randomUUID();
        UUID hospital = UUID.randomUUID();
        requests.assign(request.getId(), veterinarian, hospital);
        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(request.getId().toString()))
            .andExpect(jsonPath("$.data.petId").value(request.getPetId().toString()))
            .andExpect(jsonPath("$.data.medicalSubjectId").value(request.getMedicalSubjectId().toString()))
            .andExpect(jsonPath("$.data.channel").value("CHAT"))
            .andExpect(jsonPath("$.data.emergency").value(false))
            .andExpect(jsonPath("$.data.latitude").value(37.5))
            .andExpect(jsonPath("$.data.longitude").value(127.0))
            .andExpect(jsonPath("$.data.symptom").value("symptom"))
            .andExpect(jsonPath("$.data.veterinarianId").value(veterinarian.toString()))
            .andExpect(jsonPath("$.data.hospitalId").value(hospital.toString()));
    }
    @Test void detailHandlesUnassignedRequestWithNoSymptom() throws Exception {
        MatchingRequest request = create();
        jdbc.update("UPDATE consultation_request SET symptom_memo = NULL WHERE uuid = ?", request.getId().toString());
        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.symptom").doesNotExist())
            .andExpect(jsonPath("$.data.veterinarianId").doesNotExist())
            .andExpect(jsonPath("$.data.hospitalId").doesNotExist());
    }
    @Test void listedRequestIdOpensSameRequestDetail() throws Exception {
        MatchingRequest request = create();
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].requestId").value(request.getId().toString()))
            .andExpect(jsonPath("$.data.content[0].status").value("MATCHING"));
        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(request.getId().toString()))
            .andExpect(jsonPath("$.data.status").value("MATCHING"));
    }


    @Test void savedPetNameMatchesListAndRemainsStored() throws Exception {
        MatchingRequest request = requests.create(MatchingRequestInput.of(owner, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID().toString(),
            "CHAT", false, new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of(), "루이"));
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].petName").value("루이"))
            .andExpect(jsonPath("$.data.content[0].petNameAvailability").value("AVAILABLE"));
        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.petName").value("루이"))
            .andExpect(jsonPath("$.data.petNameAvailability").value("AVAILABLE"));
        assertEquals("루이", jdbc.queryForObject("SELECT pet_name_snapshot FROM consultation_request WHERE uuid = ?", String.class, request.getId().toString()));
    }
    @Test void legacyNameUnavailableMatchesListAndRemainsNull() throws Exception {
        MatchingRequest request = create();
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].petName").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].petNameAvailability").value("UNAVAILABLE"));
        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.petName").doesNotExist())
            .andExpect(jsonPath("$.data.petNameAvailability").value("UNAVAILABLE"));
        org.junit.jupiter.api.Assertions.assertNull(jdbc.queryForObject("SELECT pet_name_snapshot FROM consultation_request WHERE uuid = ?", String.class, request.getId().toString()));
    }


    @Test void anotherCaregiverCannotReadPersistedRequestAndSeesSame404AsMissingRequest() throws Exception {
        MatchingRequest request = create();
        UUID otherCaregiver = UUID.randomUUID();
        String otherAuth = "Bearer other";
        when(verifier.authenticate(otherAuth)).thenReturn(otherCaregiver);

        mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.requestId").value(request.getId().toString()));
        String forbiddenBody = mvc.perform(get("/api/consultations/{id}", request.getId()).header("Authorization", otherAuth))
            .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missingBody = mvc.perform(get("/api/consultations/{id}", UUID.randomUUID()).header("Authorization", otherAuth))
            .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(missingBody, forbiddenBody);
    }

}
