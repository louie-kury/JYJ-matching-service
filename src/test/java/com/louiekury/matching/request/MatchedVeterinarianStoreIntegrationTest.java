package com.louiekury.matching.request;

import com.louiekury.matching.request.adapter.out.persistence.JdbcMatchedVeterinarianStore;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "MATCHING_SCHEDULER_ISOLATED_DB", matches = "true")
@SpringBootTest
@Transactional
class MatchedVeterinarianStoreIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired JdbcMatchedVeterinarianStore store;

    @Test
    void returnsAssignedHospitalCurrentNameAfterVeterinarianMoves() {
        UUID vet = UUID.randomUUID();
        UUID hospitalA = UUID.randomUUID();
        UUID hospitalB = UUID.randomUUID();
        jdbc.update("INSERT INTO svc_clinic.hospital (uuid, name, created_at, updated_at) VALUES (?, '이전 병원', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)), (?, '새 병원', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", hospitalA.toString(), hospitalB.toString());
        jdbc.update("INSERT INTO svc_clinic.veterinarian (uuid, account_uuid, name, major, specialty, license_no, is_available, status, created_at, updated_at) VALUES (?, ?, '수의사', '전공', '진료', ?, 1, 'ACTIVE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", vet.toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        Long vetId = jdbc.queryForObject("SELECT id FROM svc_clinic.veterinarian WHERE uuid = ?", Long.class, vet.toString());
        Long hospitalAId = jdbc.queryForObject("SELECT id FROM svc_clinic.hospital WHERE uuid = ?", Long.class, hospitalA.toString());
        Long hospitalBId = jdbc.queryForObject("SELECT id FROM svc_clinic.hospital WHERE uuid = ?", Long.class, hospitalB.toString());
        jdbc.update("INSERT INTO svc_clinic.vet_hospital_affiliation (uuid, vet_id, hospital_id, started_at, ended_at) VALUES (?, ?, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))", UUID.randomUUID().toString(), vetId, hospitalAId);
        jdbc.update("INSERT INTO svc_clinic.vet_hospital_affiliation (uuid, vet_id, hospital_id, started_at) VALUES (?, ?, ?, UTC_TIMESTAMP(6))", UUID.randomUUID().toString(), vetId, hospitalBId);
        jdbc.update("UPDATE svc_clinic.hospital SET name = '변경된 병원' WHERE uuid = ?", hospitalA.toString());

        var result = store.find(vet.toString(), hospitalA.toString());
        assertTrue(result.isPresent());
        assertEquals(vet.toString(), result.get().getVeterinarianId());
        assertEquals("수의사", result.get().getName());
        assertEquals(hospitalA.toString(), result.get().getHospital().getHospitalId());
        assertEquals("변경된 병원", result.get().getHospital().getName());
    }
}
