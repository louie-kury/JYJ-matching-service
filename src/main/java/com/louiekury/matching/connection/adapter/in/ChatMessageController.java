package com.louiekury.matching.connection.adapter.in;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Operation;
import com.louiekury.matching.connection.application.ChatMessage;
import com.louiekury.matching.connection.application.ChatMessageService;
import com.louiekury.matching.global.web.response.ApiResponse;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "채팅 메시지")
@RestController
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatMessageService service;

    @Operation(summary = "채팅 메시지 전송",
        description = "매칭 요청 ID를 사용해 상담 참여자가 텍스트 메시지를 전송합니다. Idempotency-Key가 필요하며 같은 키와 다른 내용은 409입니다. 내용은 공백만 허용되지 않고 최대 4000자입니다. 종료된 방에는 전송할 수 없습니다.")
    @PostMapping("/api/consultations/{requestId}/messages")
    public ResponseEntity<ApiResponse<ChatMessage>> send(@Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable String requestId,
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "중복 요청을 구분할 멱등 키") @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @RequestBody MessageBody body) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.send(authorization, requestId, key, body.getText())));
        } catch (CannotCreateTransactionException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, exception);
        }
    }

    @Operation(summary = "채팅 메시지 목록 조회",
        description = "상담 참여자가 채팅 메시지를 순서대로 최대 100건 조회합니다. after는 마지막으로 받은 sequence이며 기본값은 0입니다. 종료된 방의 기존 메시지도 조회할 수 있습니다.")
    @GetMapping("/api/consultations/{requestId}/messages")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> recent(@Parameter(description = "매칭 요청 ID. 실제 상담 ID와 다릅니다") @PathVariable String requestId,
        @Parameter(description = "Bearer 액세스 토큰") @RequestHeader(value = "Authorization", required = false) String authorization,
        @Parameter(description = "조회할 메시지의 직전 순번. 기본값 0") @RequestParam(value = "after", defaultValue = "0") long after) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.recent(authorization, requestId, after)));
    }

    @Getter
    public static class MessageBody {
        @Schema(description = "전송할 메시지. 공백만 허용되지 않으며 최대 4000자")
        private String text;
    }
}
