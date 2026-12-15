package com.louiekury.matching.request;

import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchedVeterinarianStore;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@AutoConfigureMockMvc
class MatchedVeterinarianWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean MatchingRequestStore requests;
    @MockitoBean MatchedVeterinarianStore veterinarians;
    @MockitoBean ConsultationRequestVerifier verifier;
    private final UUID owner = UUID.randomUUID(), other = UUID.randomUUID(), request = UUID.randomUUID();
    private final UUID vet = UUID.randomUUID(), hospital = UUID.randomUUID();
    private final String auth = "Bearer owner";

    private MatchingRequest request(String state, UUID vetId, UUID hospitalId) {
        Instant now = Instant.now();
        return MatchingRequest.of(request, owner, UUID.randomUUID(), UUID.randomUUID(), "key", "CHAT", false,
            BigDecimal.ONE, BigDecimal.ONE, "symptom", List.of(), state, now, now.plusSeconds(60),
            vetId == null ? null : vetId.toString(), hospitalId == null ? null : hospitalId.toString());
    }
    private String path(UUID id) { return "/api/consultations/" + id + "/veterinarian"; }
    private void authenticated() { when(verifier.authenticate(auth)).thenReturn(owner); }

    @Test void ownerGetsAssignedVeterinarianAndHospitalNames() throws Exception {
        authenticated();
        when(requests.find(owner, request)).thenReturn(Optional.of(request("MATCHED", vet, hospital)));
        when(veterinarians.find(vet.toString(), hospital.toString())).thenReturn(Optional.of(new MatchedVeterinarianInfo(vet.toString(), "수의사 이름", new MatchedVeterinarianInfo.Hospital(hospital.toString(), "배정 병원"))));
        mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.veterinarianId").value(vet.toString()))
            .andExpect(jsonPath("$.data.name").value("수의사 이름"))
            .andExpect(jsonPath("$.data.hospital.hospitalId").value(hospital.toString()))
            .andExpect(jsonPath("$.data.hospital.name").value("배정 병원"));
        verify(veterinarians).find(vet.toString(), hospital.toString());
    }
    @Test void unauthenticatedCannotAccessRequest() throws Exception {
        when(verifier.authenticate(null)).thenThrow(new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED));
        mvc.perform(get(path(request))).andExpect(status().isUnauthorized());
        verifyNoInteractions(requests, veterinarians);
    }
    @Test void malformedRequestIdIsRejected() throws Exception {
        authenticated();
        mvc.perform(get("/api/consultations/not-a-uuid/veterinarian").header("Authorization", auth)).andExpect(status().isBadRequest());
        verifyNoInteractions(requests, veterinarians);
    }
    @Test void otherOwnersAndMissingRequestsAreIndistinguishable() throws Exception {
        UUID missing = UUID.randomUUID();
        when(verifier.authenticate(auth)).thenReturn(other);
        when(requests.find(other, request)).thenReturn(Optional.empty());
        when(requests.find(other, missing)).thenReturn(Optional.empty());
        String inaccessible = mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String absent = mvc.perform(get(path(missing)).header("Authorization", auth)).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertEquals(absent, inaccessible);
        verifyNoInteractions(veterinarians);
    }
    @Test void matchingRequestCannotSeeVeterinarian() throws Exception { expectConflict("MATCHING"); }
    @Test void cancelledRequestCannotSeeVeterinarian() throws Exception { expectConflict("CANCELLED"); }
    @Test void expiredRequestCannotSeeVeterinarian() throws Exception { expectConflict("EXPIRED"); }
    private void expectConflict(String state) throws Exception {
        authenticated();
        when(requests.find(owner, request)).thenReturn(Optional.of(request(state, null, null)));
        mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isConflict());
        verifyNoInteractions(veterinarians);
    }
    @Test void missingVeterinarianIdIsServerError() throws Exception { expectMissingAssignment(null, hospital); }
    @Test void missingHospitalIdIsServerError() throws Exception { expectMissingAssignment(vet, null); }
    private void expectMissingAssignment(UUID vetId, UUID hospitalId) throws Exception {
        authenticated();
        when(requests.find(owner, request)).thenReturn(Optional.of(request("MATCHED", vetId, hospitalId)));
        mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isInternalServerError());
        verifyNoInteractions(veterinarians);
    }
    @Test void missingClinicDataIsUnavailable() throws Exception {
        authenticated();
        when(requests.find(owner, request)).thenReturn(Optional.of(request("MATCHED", vet, hospital)));
        when(veterinarians.find(vet.toString(), hospital.toString())).thenReturn(Optional.empty());
        mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isServiceUnavailable());
    }
    @Test void clinicFailureIsUnavailable() throws Exception {
        authenticated();
        when(requests.find(owner, request)).thenReturn(Optional.of(request("MATCHED", vet, hospital)));
        when(veterinarians.find(vet.toString(), hospital.toString())).thenThrow(new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE));
        mvc.perform(get(path(request)).header("Authorization", auth)).andExpect(status().isServiceUnavailable());
    }
}
