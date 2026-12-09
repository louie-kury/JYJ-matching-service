package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.GetMedicalSubjectsPort;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MedicalSubjectPersistenceAdapter implements GetMedicalSubjectsPort {

    private final JdbcTemplate jdbc;

    @Override
    public List<MedicalSubjectResult> getMedicalSubjects() {
        return jdbc.query("SELECT uuid, name FROM medical_subject ORDER BY name, uuid",
            (rs, row) -> new MedicalSubjectResult(rs.getString("uuid"), rs.getString("name")));
    }
}
