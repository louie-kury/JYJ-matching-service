package com.louiekury.matching.request.adapter.in.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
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

@Tag(name = "매칭된 수의사")
@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class MatchedVeterinarianController {

    private final GetMatchedVeterinarianUseCase service;

    @Operation(summary = "매칭된 수의사 정보 조회",
        description = "본인 요청에 매칭된 수의사와 병원의 현재 이름을 조회합니다. 매칭 전에는 409, 없는 요청 또는 타인의 요청은 404, 관련 서비스 조회 실패는 503입니다.")
    @GetMapping("/{requestId}/veterinarian")
    public ApiResponse<MatchedVeterinarianInfo> get(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable("requestId") String requestId) {
        return ApiResponse.success(service.get(authorization, requestId));
    }
}
