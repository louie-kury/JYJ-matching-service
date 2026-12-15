package com.louiekury.matching.request.adapter.in.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "매칭 상태 구독")
@RestController
@RequiredArgsConstructor
public class MatchingStatusStreamController {

    private final MatchingStatusStreamWebAdapter adapter;

    @Operation(summary = "매칭 상태 실시간 구독",
        description = "매칭 요청 ID로 상태 이벤트를 구독합니다. 연결 직후 현재 상태를 보내며 MATCHED, CANCELLED, EXPIRED에서 종료합니다. 이벤트 재생은 지원하지 않아 재연결 시 현재 상태를 다시 확인해야 합니다.")
    @GetMapping(value = "/api/consultations/{requestId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "Gateway가 전달하는 내부 인증 정보") @RequestHeader(value = "X-Internal-Token", required = false) String internalToken,
        @Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable UUID requestId) {
        SseEmitter emitter = adapter.stream(authorization, internalToken, requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header("X-Accel-Buffering", "no").contentType(MediaType.TEXT_EVENT_STREAM).body(emitter);
    }
}
