package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.request.adapter.in.web.dto.request.ConsultationRequestBody;
import com.louiekury.matching.request.adapter.in.web.dto.response.ConsultationResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingStatusResponse;
import java.util.UUID;

import com.louiekury.matching.global.web.response.ApiResponse;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class ConsultationController {

    private final ConsultationWebAdapter adapter;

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
