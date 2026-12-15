package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MatchingCancellationResponse {

    @Schema(description = "취소된 매칭 요청 ID")
    private final UUID requestId;
    @Schema(description = "취소 후 매칭 요청 상태")
    private final String status;

    public static MatchingCancellationResponse cancelled(UUID requestId) {
        return new MatchingCancellationResponse(requestId, "CANCELLED");
    }
}
