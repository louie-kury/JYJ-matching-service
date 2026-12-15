package com.louiekury.matching.termination.adapter.in;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import com.louiekury.matching.termination.application.TerminationAcceptance;
import com.louiekury.matching.termination.application.TerminationService;
import com.louiekury.matching.termination.application.TerminationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "상담 종료")
@RestController
@RequiredArgsConstructor
public class TerminationController {

    private final TerminationService service;

    @Operation(summary = "채팅 상담 종료 요청",
        description = "실제 상담 ID와 Idempotency-Key를 사용하며 본문은 비워 둡니다. 채팅 종료는 현재 동기 처리 후 202로 응답합니다. 화상 상담 종료는 현재 지원하지 않아 503을 반환합니다.")
    @PostMapping("/api/consultations/{consultationId}/termination")
    public ResponseEntity<ApiResponse<TerminationAcceptance>> terminate(
        @Parameter(description = "실제 상담 ID") @PathVariable String consultationId,
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "중복 요청을 구분할 멱등 키") @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @RequestBody(required = false) byte[] body) {
        if (body != null && body.length != 0) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.terminate(authorization, consultationId, key)));
    }

    @Operation(summary = "상담 종료 결과 조회",
        description = "실제 상담 ID와 종료 작업 ID로 보호자 또는 배정 수의사가 종료 결과를 조회합니다.")
    @GetMapping("/api/consultations/{consultationId}/termination-actions/{actionId}")
    public ResponseEntity<ApiResponse<TerminationStatus>> status(
        @Parameter(description = "실제 상담 ID") @PathVariable String consultationId, @Parameter(description = "상담 종료 작업 ID") @PathVariable String actionId,
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.status(authorization, consultationId, actionId)));
    }
}
