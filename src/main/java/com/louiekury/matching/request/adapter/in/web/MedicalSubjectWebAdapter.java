package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.adapter.in.web.dto.response.MedicalSubjectResponseDto;
import com.louiekury.matching.request.application.port.in.GetMedicalSubjectsUseCase;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MedicalSubjectWebAdapter {

    private final GetMedicalSubjectsUseCase useCase;
    private final ConsultationRequestVerifier verifier;

    public ResponseEntity<ApiResponse<List<MedicalSubjectResponseDto>>> getMedicalSubjects(String authorization) {
        verifier.authenticate(authorization);
        return ResponseEntity.ok(ApiResponse.success(useCase.getMedicalSubjects().stream()
            .map(MedicalSubjectResponseDto::from).toList()));
    }
}
