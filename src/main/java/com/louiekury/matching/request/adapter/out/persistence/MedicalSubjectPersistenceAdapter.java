package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.GetMedicalSubjectsPort;
import com.louiekury.matching.request.application.port.out.MedicalSubjectExistsPort;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MedicalSubjectPersistenceAdapter implements GetMedicalSubjectsPort, MedicalSubjectExistsPort {

    private final JdbcTemplate jdbc;

    @Override
    public boolean exists(UUID medicalSubjectId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM medical_subject WHERE uuid = ?", Integer.class,
            medicalSubjectId.toString());
        return count != null && count > 0;
    }

    @Override
    public List<MedicalSubjectResult> getMedicalSubjects() {
        return jdbc.query("SELECT uuid, name FROM medical_subject ORDER BY name, uuid",
            (rs, row) -> new MedicalSubjectResult(rs.getString("uuid"), rs.getString("name")));
    }
}
