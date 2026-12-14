package com.louiekury.matching.connection.adapter.in;

import com.louiekury.matching.connection.application.ConnectionResult;
import com.louiekury.matching.connection.application.CreateConnectionUseCase;
import com.louiekury.matching.global.web.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ConnectionController {

    private final CreateConnectionUseCase service;

    @PostMapping("/api/consultations/{requestId}/connections")
    public ResponseEntity<ApiResponse<ConnectionResult>> create(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @PathVariable String requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.create(authorization, requestId, key)));
    }
}
