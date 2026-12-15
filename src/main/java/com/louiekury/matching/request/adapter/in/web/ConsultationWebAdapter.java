package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.request.adapter.in.web.dto.request.ConsultationRequestBody;
import com.louiekury.matching.request.adapter.in.web.dto.response.ConsultationResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingCancellationResponse;
import com.louiekury.matching.request.application.port.in.CancelMatchingRequestUseCase;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingStatusResponse;
import com.louiekury.matching.request.application.port.in.GetMatchingStatusUseCase;
import java.util.UUID;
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
    private final GetMatchingStatusUseCase matchingStatus;
    private final CancelMatchingRequestUseCase cancellation;

    public ResponseEntity<ApiResponse<MatchingCancellationResponse>> cancel(String authorization, UUID requestId) {
        if (!cancellation.cancel(authorization, requestId)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return ResponseEntity.ok(ApiResponse.success(MatchingCancellationResponse.cancelled(requestId)));
    }

    public ResponseEntity<ApiResponse<MatchingStatusResponse>> getMatchingStatus(String authorization, UUID requestId) {
        return ResponseEntity.ok(ApiResponse.success(
            MatchingStatusResponse.from(matchingStatus.getMatchingStatus(authorization, requestId))));
    }

    public ResponseEntity<ApiResponse<ConsultationResponse>> apply(String authorization,
        String idempotencyKey, ConsultationRequestBody body) {

        if (authorization == null || !authorization.matches("(?i)^Bearer [^\\s]+$")) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }

        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }

        var request = service.apply(authorization, body.getPetId(), body.getMedicalSubjectId(), idempotencyKey,
            body.getChannel(), body.getIsEmergency(), body.getLocation().getLatitude(), body.getLocation().getLongitude(),
            body.getSymptom(), body.getPreference());

        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            ConsultationResponse.of(request.getId(), request.getStatus(), request.getRequestedAt())));
    }
}
