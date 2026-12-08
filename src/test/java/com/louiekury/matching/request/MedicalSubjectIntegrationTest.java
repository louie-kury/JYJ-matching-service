package com.louiekury.matching.request;

import java.util.List;
import com.louiekury.matching.request.application.port.in.GetMedicalSubjectsUseCase;
import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MATCHING_DB_INTEGRATION", matches = "true")
@SpringBootTest(properties = "spring.autoconfigure.exclude=")
class MedicalSubjectIntegrationTest {
    @Autowired GetMedicalSubjectsUseCase subjects;
    @Autowired JdbcTemplate jdbc;

    @Test void initialSubjectsHaveStableIdsAndNames() {
        var all = subjects.getMedicalSubjects();
        assertTrue(all.stream().anyMatch(s -> s.getMedicalSubjectId().equals("c642b014-4e47-4df8-ad99-40d4e4bd0001") && s.getName().equals("내과")));
        assertTrue(all.stream().map(MedicalSubjectResult::getName).toList()
            .containsAll(List.of("내과", "외과", "피부과", "안과", "치과", "기타")));
    }

    @Test void duplicateUuidIsRejected() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "INSERT INTO medical_subject (uuid, name) VALUES (?, ?)",
            "c642b014-4e47-4df8-ad99-40d4e4bd0001", "duplicate-test"));
    }

    @Test void duplicateNameIsRejected() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "INSERT INTO medical_subject (uuid, name) VALUES (?, ?)",
            "c642b014-4e47-4df8-ad99-40d4e4bd9999", "내과"));
    }
}
