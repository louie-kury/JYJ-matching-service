package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.application.port.in.GetMatchedVeterinarianUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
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
public class MatchedVeterinarianController {

    private final GetMatchedVeterinarianUseCase service;

    @Operation(summary = "매칭된 수의사 정보 조회")
    @GetMapping("/{requestId}/veterinarian")
    public ApiResponse<MatchedVeterinarianInfo> get(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @PathVariable("requestId") String requestId) {
        return ApiResponse.success(service.get(authorization, requestId));
    }
}
