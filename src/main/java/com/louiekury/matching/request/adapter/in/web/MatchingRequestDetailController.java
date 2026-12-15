package com.louiekury.matching.request.adapter.in.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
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

@Tag(name = "매칭 요청 상세")
@RestController
@RequestMapping("/api/consultations")
@RequiredArgsConstructor
public class MatchingRequestDetailController {

    private final GetMatchingRequestDetailUseCase service;

    @Operation(summary = "본인 매칭 요청 상세 조회",
        description = "보호자 본인의 매칭 요청 정보를 조회합니다. requestId는 실제 상담 ID가 아닙니다. 존재하지 않거나 다른 사람의 요청은 404입니다.")
    @GetMapping("/{requestId}")
    public ApiResponse<MatchingRequestDetailResponse> get(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable("requestId") String requestId) {
        return ApiResponse.success(MatchingRequestDetailResponse.from(service.get(authorization, requestId)));
    }
}
