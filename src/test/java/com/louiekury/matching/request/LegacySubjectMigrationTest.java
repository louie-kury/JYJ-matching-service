package com.louiekury.matching.request;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "MATCHING_LEGACY_FIXTURE", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
class LegacySubjectMigrationTest {
    @Autowired JdbcTemplate jdbc;

    @Test void existingRequestStillPointsToInternalMedicine() {
        var rows = jdbc.queryForList("""
            SELECT r.medical_subject_uuid, r.status, s.name
            FROM consultation_request r JOIN medical_subject s ON s.uuid = r.medical_subject_uuid
            WHERE r.uuid = 'rq000000-0000-4000-8000-000000000001'
            """);
        assertEquals(1, rows.size());
        assertEquals("c642b014-4e47-4df8-ad99-40d4e4bd0001", rows.get(0).get("medical_subject_uuid"));
        assertEquals("내과", rows.get(0).get("name"));
        assertEquals("ASSIGNED", rows.get(0).get("status"));
    }
}
