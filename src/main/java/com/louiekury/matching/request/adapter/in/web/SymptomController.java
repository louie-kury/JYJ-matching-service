package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.SymptomResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "증상 목록")
@RestController
@RequestMapping("/api/symptoms")
@RequiredArgsConstructor
public class SymptomController {

    private final SymptomWebAdapter adapter;

    @Operation(summary = "증상 목록 조회",
        description = "상담 신청 시 참고할 증상 목록을 조회합니다. 인증이 필요하며 인증 실패는 401입니다.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<SymptomResponseDto>>> getSymptoms(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization) {
        return adapter.getSymptoms(authorization);
    }
}
