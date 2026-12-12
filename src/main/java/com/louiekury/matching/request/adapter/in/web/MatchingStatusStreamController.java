package com.louiekury.matching.request.adapter.in.web;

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

@RestController
@RequiredArgsConstructor
public class MatchingStatusStreamController {

    private final MatchingStatusStreamWebAdapter adapter;

    @GetMapping(value = "/api/consultations/{requestId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "X-Internal-Token", required = false) String internalToken,
        @PathVariable UUID requestId) {
        SseEmitter emitter = adapter.stream(authorization, internalToken, requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header("X-Accel-Buffering", "no").contentType(MediaType.TEXT_EVENT_STREAM).body(emitter);
    }
}
