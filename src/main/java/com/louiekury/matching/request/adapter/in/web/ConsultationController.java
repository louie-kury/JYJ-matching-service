package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.request.adapter.in.web.dto.request.ConsultationRequestBody;
import com.louiekury.matching.request.adapter.in.web.dto.response.ConsultationResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingCancellationResponse;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingStatusResponse;
import java.util.UUID;

import com.louiekury.matching.global.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.louiekury.matching.request.application.service.GetConsultationListService;
import com.louiekury.matching.request.application.port.in.dto.ConsultationListPage;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class ConsultationController {

    private final ConsultationWebAdapter adapter;
    private final ConsultationRequestVerifier verifier;
    private final GetConsultationListService consultationList;

    @Operation(summary = "내 매칭 요청 목록 조회 (상담 이력 연동 전)")
    @GetMapping
    public ResponseEntity<ApiResponse<ConsultationListPage>> list(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestParam(value = "petId", required = false) String petId,
        @RequestParam(value = "status", required = false) String status,
        @RequestParam(value = "page", required = false) String page,
        @RequestParam(value = "size", required = false) String size) {
        return ResponseEntity.ok(ApiResponse.success(consultationList.get(authorization, petId, status, page, size)));
    }

    @Operation(summary = "매칭 요청 취소")
    @PostMapping("/{requestId}/cancellation")
    public ResponseEntity<ApiResponse<MatchingCancellationResponse>> cancel(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @PathVariable UUID requestId,
        HttpServletRequest request) throws IOException {
        verifier.authenticate(authorization);

        if (request.getContentLengthLong() > 0 || request.getInputStream().read() != -1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }

        return adapter.cancel(authorization, requestId);
    }

    @Operation(summary = "매칭 상태 조회")
    @GetMapping("/{requestId}/matching")
    public ResponseEntity<ApiResponse<MatchingStatusResponse>> getMatchingStatus(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @PathVariable UUID requestId) {
        return adapter.getMatchingStatus(authorization, requestId);
    }

    @Operation(summary = "상담 신청")
    @PostMapping
    public ResponseEntity<ApiResponse<ConsultationResponse>> apply(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody ConsultationRequestBody body) {
        return adapter.apply(authorization, idempotencyKey, body);
    }
}
