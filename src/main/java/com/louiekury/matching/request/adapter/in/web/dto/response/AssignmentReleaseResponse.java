package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class AssignmentReleaseResponse {

    @Schema(description = "배정을 해제한 매칭 요청 ID")
    private final UUID requestId;
    @Schema(description = "배정 해제 후 상태")
    private final String status;

    public static AssignmentReleaseResponse released(UUID requestId) {
        return new AssignmentReleaseResponse(requestId, "RELEASED");
    }
}
