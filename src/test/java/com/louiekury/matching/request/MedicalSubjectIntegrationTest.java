package com.louiekury.matching.request;

import java.util.Map;
import java.util.stream.Collectors;
import com.louiekury.matching.request.application.port.in.GetMedicalSubjectsUseCase;
import com.louiekury.matching.request.application.port.out.MedicalSubjectExistsPort;
import java.util.UUID;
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
    @Autowired MedicalSubjectExistsPort subjectExistence;
    @Autowired JdbcTemplate jdbc;

    @Test void initialSubjectsHaveStableIdsAndNames() {
        var actual = subjects.getMedicalSubjects().stream().collect(Collectors.toMap(
            subject -> subject.getMedicalSubjectId(), subject -> subject.getName()));
        var expected = Map.of(
            "c642b014-4e47-4df8-ad99-40d4e4bd0001", "내과",
            "c642b014-4e47-4df8-ad99-40d4e4bd0002", "외과",
            "c642b014-4e47-4df8-ad99-40d4e4bd0003", "피부과",
            "c642b014-4e47-4df8-ad99-40d4e4bd0004", "안과",
            "c642b014-4e47-4df8-ad99-40d4e4bd0005", "치과",
            "c642b014-4e47-4df8-ad99-40d4e4bd0006", "기타");
        expected.forEach((id, name) -> assertEquals(name, actual.get(id), id));
    }

    @Test void existingSubjectIsRecognized() {
        assertTrue(subjectExistence.exists(UUID.fromString("c642b014-4e47-4df8-ad99-40d4e4bd0001")));
    }

    @Test void unknownSubjectIsNotRecognized() {
        assertFalse(subjectExistence.exists(UUID.randomUUID()));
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
