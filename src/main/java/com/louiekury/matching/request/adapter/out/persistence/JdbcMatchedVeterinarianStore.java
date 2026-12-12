package com.louiekury.matching.request.adapter.out.persistence;

import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
import com.louiekury.matching.request.application.port.out.MatchedVeterinarianStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JdbcMatchedVeterinarianStore implements MatchedVeterinarianStore {

    private final JdbcTemplate jdbc;

    @Override
    public Optional<MatchedVeterinarianInfo> find(UUID veterinarianId, UUID hospitalId) {
        try {
            return jdbc.query("""
                SELECT v.name AS vet_name, h.name AS hospital_name
                  FROM svc_clinic.veterinarian v CROSS JOIN svc_clinic.hospital h
                 WHERE v.uuid = ? AND h.uuid = ?
                """, (rs, row) -> new MatchedVeterinarianInfo(veterinarianId, rs.getString("vet_name"),
                    new MatchedVeterinarianInfo.Hospital(hospitalId, rs.getString("hospital_name"))),
                veterinarianId.toString(), hospitalId.toString()).stream().findFirst();
        } catch (DataAccessException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }
}
