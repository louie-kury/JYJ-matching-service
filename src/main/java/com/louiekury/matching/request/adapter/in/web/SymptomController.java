package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.SymptomResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/symptoms")
@RequiredArgsConstructor
public class SymptomController {

    private final SymptomWebAdapter adapter;

    @Operation(summary = "증상 목록 조회")
    @GetMapping
    public ResponseEntity<ApiResponse<List<SymptomResponseDto>>> getSymptoms(
        @RequestHeader(value = "Authorization", required = false) String authorization) {
        return adapter.getSymptoms(authorization);
    }
}
