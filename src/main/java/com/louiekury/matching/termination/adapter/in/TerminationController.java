package com.louiekury.matching.termination.adapter.in;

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

@RestController
@RequiredArgsConstructor
public class TerminationController {

    private final TerminationService service;

    @PostMapping("/api/consultations/{consultationId}/termination")
    public ResponseEntity<ApiResponse<TerminationAcceptance>> terminate(
        @PathVariable String consultationId,
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @RequestBody(required = false) byte[] body) {
        if (body != null && body.length != 0) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.terminate(authorization, consultationId, key)));
    }

    @GetMapping("/api/consultations/{consultationId}/termination-actions/{actionId}")
    public ResponseEntity<ApiResponse<TerminationStatus>> status(
        @PathVariable String consultationId, @PathVariable String actionId,
        @RequestHeader(value = "Authorization", required = false) String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.status(authorization, consultationId, actionId)));
    }
}
