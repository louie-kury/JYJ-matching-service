package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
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
    @Schema(description = "생성된 매칭 요청 ID. 상담 ID와 다릅니다")
    private final UUID requestId;
    @Schema(description = "매칭 요청 상태")
    private final String status;
    @Schema(description = "매칭 요청 시각")
    private final Instant requestedAt;

    public static ConsultationResponse of(UUID requestId, String status, Instant requestedAt) {
        return new ConsultationResponse(requestId, status, requestedAt);
    }
}
