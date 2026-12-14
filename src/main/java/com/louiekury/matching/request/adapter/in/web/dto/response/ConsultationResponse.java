package com.louiekury.matching.request.adapter.in.web.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@Getter
@EqualsAndHashCode
@ToString
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
@Builder(access = AccessLevel.PRIVATE)
public class ConsultationResponse {
    private final UUID requestId;
    private final String status;
    private final Instant requestedAt;

    public static ConsultationResponse of(UUID requestId, String status, Instant requestedAt) {
        return new ConsultationResponse(requestId, status, requestedAt);
    }
}
