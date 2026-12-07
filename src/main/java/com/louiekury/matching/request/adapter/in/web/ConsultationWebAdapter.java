package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.request.adapter.in.web.dto.request.ConsultationRequestBody;
import com.louiekury.matching.request.adapter.in.web.dto.response.ConsultationResponse;
import com.louiekury.matching.request.application.port.in.ApplyConsultationUseCase;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ConsultationWebAdapter {

    private final ApplyConsultationUseCase service;

    public ResponseEntity<ApiResponse<ConsultationResponse>> apply(String authorization,
        String idempotencyKey, ConsultationRequestBody body) {

        if (authorization == null || !authorization.matches("(?i)^Bearer [^\\s]+$")) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }

        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }

        var request = service.apply(authorization, body.getPetId(), body.getMedicalSubjectId(), idempotencyKey,
            body.getChannel(), body.getIsEmergency(), body.getLocation().getLatitude(), body.getLocation().getLongitude(), body.getSymptom());

        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            ConsultationResponse.of(request.getId(), request.getStatus(), request.getRequestedAt())));
    }
}
