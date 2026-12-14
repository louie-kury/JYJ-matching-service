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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "MATCHING_DB_INTEGRATION", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
@AutoConfigureMockMvc
class ConsultationListIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired MatchingRequestService service;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ConsultationRequestVerifier verifier;
    final UUID owner = UUID.randomUUID();
    final UUID other = UUID.randomUUID();
    final UUID pet = UUID.randomUUID();
    final UUID subject = UUID.randomUUID();
    final String auth = "Bearer test";

    @BeforeEach void auth() { when(verifier.authenticate(auth)).thenReturn(owner); }
    @AfterEach void clear() {
        for (UUID id : List.of(owner, other)) {
            jdbc.update("DELETE FROM request_media WHERE request_id IN (SELECT id FROM consultation_request WHERE caregiver_uuid = ?)", id.toString());
            jdbc.update("DELETE FROM consultation_request WHERE caregiver_uuid = ?", id.toString());
        }
    }
    MatchingRequest create(UUID caregiver, UUID animal, String key) {
        return service.create(MatchingRequestInput.of(caregiver, animal, subject, key, "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of()));
    }
    @Test void emptyListReturnsEmptyPage() throws Exception {
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0))
            .andExpect(jsonPath("$.data.totalElements").value(0));
    }
    @Test void ownerFilteringAlsoProtectsTotalCount() throws Exception {
        MatchingRequest mine = create(owner, pet, "mine");
        create(other, pet, "other");
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].requestId").value(mine.getId().toString()))
            .andExpect(jsonPath("$.data.totalElements").value(1));
    }
    @Test void petAndStatusFiltersApplyTogether() throws Exception {
        MatchingRequest selected = create(owner, pet, "selected");
        MatchingRequest otherPet = create(owner, UUID.randomUUID(), "other-pet");
        MatchingRequest otherStatus = create(owner, pet, "other-status");
        service.cancel(owner, selected.getId());
        service.cancel(owner, otherPet.getId());
        mvc.perform(get("/api/consultations").header("Authorization", auth)
                .param("petId", pet.toString()).param("status", "CANCELLED"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].requestId").value(selected.getId().toString()))
            .andExpect(jsonPath("$.data.totalElements").value(1));
    }
    @Test void overdueMatchingRequestIsIncludedInExpiredFilter() throws Exception {
        MatchingRequest due = create(owner, pet, "due");
        jdbc.update("UPDATE consultation_request SET expire_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE uuid = ?", due.getId().toString());
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("status", "EXPIRED"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].requestId").value(due.getId().toString()))
            .andExpect(jsonPath("$.data.content[0].status").value("EXPIRED"))
            .andExpect(jsonPath("$.data.totalElements").value(1));
    }
    @Test void pagesHaveStableTieOrderAndCounts() throws Exception {
        MatchingRequest a = create(owner, pet, "first");
        MatchingRequest b = create(owner, pet, "second");
        jdbc.update("UPDATE consultation_request SET requested_at = '2026-01-01 00:00:00' WHERE caregiver_uuid = ?", owner.toString());
        String first = a.getId().toString().compareTo(b.getId().toString()) > 0 ? a.getId().toString() : b.getId().toString();
        String second = first.equals(a.getId().toString()) ? b.getId().toString() : a.getId().toString();
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("page", "0").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].requestId").value(first))
            .andExpect(jsonPath("$.data.totalElements").value(2)).andExpect(jsonPath("$.data.hasNext").value(true));
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("page", "1").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].requestId").value(second))
            .andExpect(jsonPath("$.data.totalElements").value(2)).andExpect(jsonPath("$.data.hasNext").value(false));
        mvc.perform(get("/api/consultations").header("Authorization", auth).param("page", "2").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));
    }
    @Test void verifiedPetNameSnapshotSurvivesIdempotentRetry() throws Exception {
        MatchingRequest first = service.create(MatchingRequestInput.of(owner, pet, subject, "snapshot-key", "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of(), "루이"));
        MatchingRequest retry = service.create(MatchingRequestInput.of(owner, pet, subject, "snapshot-key", "CHAT", false,
            new BigDecimal("37.5"), new BigDecimal("127.0"), "symptom", List.of(), "바뀐 이름"));
        org.junit.jupiter.api.Assertions.assertEquals(first.getId(), retry.getId());
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].requestId").value(first.getId().toString()))
            .andExpect(jsonPath("$.data.content[0].petName").value("루이"))
            .andExpect(jsonPath("$.data.content[0].petNameAvailability").value("AVAILABLE"));
    }
    @Test void legacyRequestWithoutNameIsExplicitlyUnavailable() throws Exception {
        create(owner, pet, "legacy");
        mvc.perform(get("/api/consultations").header("Authorization", auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].petName").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].petNameAvailability").value("UNAVAILABLE"));
    }

}
