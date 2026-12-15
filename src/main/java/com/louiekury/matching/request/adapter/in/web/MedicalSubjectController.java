package com.louiekury.matching.request.adapter.in.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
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

@Tag(name = "진료 과목")
@RestController
@RequestMapping("/api/medical-subjects")
@RequiredArgsConstructor
public class MedicalSubjectController {

    private final MedicalSubjectWebAdapter adapter;

    @Operation(summary = "진료 과목 목록 조회",
        description = "상담 신청 시 사용할 진료 과목 ID와 이름 목록을 조회합니다. 인증이 필요하며 인증 실패는 401입니다.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<MedicalSubjectResponseDto>>> getMedicalSubjects(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization) {
        return adapter.getMedicalSubjects(authorization);
    }
}
