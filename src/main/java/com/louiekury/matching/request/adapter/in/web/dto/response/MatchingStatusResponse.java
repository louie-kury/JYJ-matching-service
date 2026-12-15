package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@Getter
@EqualsAndHashCode
@ToString
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MatchingStatusResponse {

    @Schema(description = "매칭 요청 ID")
    private final UUID requestId;
    @Schema(description = "현재 매칭 상태")
    private final String status;
    @Schema(description = "요청 시각")
    private final Instant requestedAt;
    @Schema(description = "요청 만료 시각")
    private final Instant expiresAt;
    @Schema(description = "요청 후 경과 시간(초)")
    private final long elapsedSeconds;
    @Schema(description = "배정된 수의사 ID. 매칭 전에는 비어 있습니다")
    private final String veterinarianId;
    @Schema(description = "배정된 병원 ID. 매칭 전에는 비어 있습니다")
    private final String hospitalId;

    public static MatchingStatusResponse from(MatchingRequest request) {
        String status = switch (request.getStatus()) {
            case "MATCHING" -> "MATCHING";
            case "MATCHED" -> "MATCHED";
            case "CANCELLED" -> "CANCELLED";
            case "EXPIRED" -> "EXPIRED";
            default -> throw new IllegalStateException("Unknown matching request status");
        };
        boolean matched = "MATCHED".equals(status);
        if (matched && (request.getVeterinarianId() == null || request.getHospitalId() == null)) {
            throw new IllegalStateException("Matched request has no assigned veterinarian or hospital");
        }
        long elapsedSeconds = Math.max(0, Duration.between(request.getRequestedAt(), Instant.now()).getSeconds());
        return new MatchingStatusResponse(request.getId(), status, request.getRequestedAt(), request.getExpiresAt(),
            elapsedSeconds, matched ? request.getVeterinarianId() : null, matched ? request.getHospitalId() : null);
    }
}
