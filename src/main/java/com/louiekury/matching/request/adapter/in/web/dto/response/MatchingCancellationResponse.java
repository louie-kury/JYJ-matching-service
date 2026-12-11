package com.louiekury.matching.request.adapter.in.web.dto.response;

import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MatchingCancellationResponse {

    private final UUID requestId;
    private final String status;

    public static MatchingCancellationResponse cancelled(UUID requestId) {
        return new MatchingCancellationResponse(requestId, "CANCELLED");
    }
}
