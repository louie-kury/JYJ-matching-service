package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MatchingRequestDetailResponse;
import com.louiekury.matching.request.application.port.in.GetMatchingRequestDetailUseCase;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class MatchingRequestDetailController {

    private final GetMatchingRequestDetailUseCase service;

    @Operation(summary = "본인 매칭 요청 상세 조회")
    @GetMapping("/{requestId}")
    public ApiResponse<MatchingRequestDetailResponse> get(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @PathVariable("requestId") String requestId) {
        return ApiResponse.success(MatchingRequestDetailResponse.from(service.get(authorization, requestId)));
    }
}
