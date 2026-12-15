package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import com.louiekury.matching.request.application.port.out.GetMedicalSubjectsPort;
import com.louiekury.matching.request.application.port.out.MedicalSubjectExistsPort;
import com.louiekury.matching.request.application.port.out.SymptomCatalogPort;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MedicalSubjectPersistenceAdapter implements GetMedicalSubjectsPort, MedicalSubjectExistsPort, SymptomCatalogPort {

    private final JdbcTemplate jdbc;

    @Override
    public boolean exists(UUID medicalSubjectId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM medical_subject WHERE uuid = ?", Integer.class,
            medicalSubjectId.toString());
        return count != null && count > 0;
    }

    @Override
    public UUID idOfName(String name) {
        List<String> rows = jdbc.query("SELECT uuid FROM medical_subject WHERE name = ?",
            (rs, row) -> rs.getString("uuid"), name);
        if (rows == null || rows.size() != 1) return null;
        return UUID.fromString(rows.get(0));
    }

    @Override
    public List<MedicalSubjectResult> getMedicalSubjects() {
        return jdbc.query("SELECT uuid, name FROM medical_subject ORDER BY name, uuid",
            (rs, row) -> new MedicalSubjectResult(rs.getString("uuid"), rs.getString("name")));
    }

    @Override
    public int count() {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM svc_care.symptom", Integer.class);
            return count == null ? -1 : count;
        } catch (DataAccessException exception) {
            return -1;
        }
    }

    @Override
    public List<MedicalSubjectResult> list() {
        try {
            return jdbc.query("SELECT uuid, name FROM svc_care.symptom ORDER BY name, uuid",
                (rs, row) -> new MedicalSubjectResult(rs.getString("uuid"), rs.getString("name")));
        } catch (DataAccessException exception) {
            return List.of();
        }
    }
}
