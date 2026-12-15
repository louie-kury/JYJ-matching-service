package com.louiekury.matching.connection.adapter.in;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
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

@Tag(name = "상담 연결")
@RestController
@RequiredArgsConstructor
public class ConnectionController {

    private final CreateConnectionUseCase service;

    @Operation(summary = "상담 연결 준비",
        description = "매칭 요청 ID와 Idempotency-Key로 상담과 채팅방 또는 화상 세션을 생성하거나 재사용합니다. 보호자 또는 배정 수의사만 이용하며 준비 상태가 실제 참여자의 연결을 보장하지 않습니다. 요청 상태나 멱등키 충돌은 409, 저장소 장애는 503입니다.")
    @PostMapping("/api/consultations/{requestId}/connections")
    public ResponseEntity<ApiResponse<ConnectionResult>> create(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "중복 요청을 구분할 멱등 키") @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable String requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.create(authorization, requestId, key)));
    }
}
