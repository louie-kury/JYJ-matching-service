package com.louiekury.matching.request.adapter.in.web;

import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.request.adapter.in.web.dto.response.MedicalSubjectResponseDto;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/medical-subjects")
@RequiredArgsConstructor
public class MedicalSubjectController {

    private final MedicalSubjectWebAdapter adapter;

    @Operation(summary = "진료 과목 목록 조회")
    @GetMapping
    public ResponseEntity<ApiResponse<List<MedicalSubjectResponseDto>>> getMedicalSubjects(
        @RequestHeader(value = "Authorization", required = false) String authorization) {
        return adapter.getMedicalSubjects(authorization);
    }
}
