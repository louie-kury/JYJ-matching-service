package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.SymptomResponseDto;
import com.louiekury.matching.request.application.port.in.GetSymptomsUseCase;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SymptomWebAdapter {

    private final GetSymptomsUseCase useCase;
    private final ConsultationRequestVerifier verifier;

    public ResponseEntity<ApiResponse<List<SymptomResponseDto>>> getSymptoms(String authorization) {
        verifier.authenticate(authorization);
        return ResponseEntity.ok(ApiResponse.success(useCase.getSymptoms().stream()
            .map(SymptomResponseDto::from).toList()));
    }
}
