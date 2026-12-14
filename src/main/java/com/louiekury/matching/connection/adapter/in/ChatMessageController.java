package com.louiekury.matching.connection.adapter.in;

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

@RestController
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatMessageService service;

    @PostMapping("/api/consultations/{requestId}/messages")
    public ResponseEntity<ApiResponse<ChatMessage>> send(@PathVariable String requestId,
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @RequestBody MessageBody body) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.send(authorization, requestId, key, body.getText())));
        } catch (CannotCreateTransactionException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE, exception);
        }
    }

    @GetMapping("/api/consultations/{requestId}/messages")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> recent(@PathVariable String requestId,
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestParam(value = "after", defaultValue = "0") long after) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(service.recent(authorization, requestId, after)));
    }

    @Getter
    public static class MessageBody {
        private String text;
    }
}
