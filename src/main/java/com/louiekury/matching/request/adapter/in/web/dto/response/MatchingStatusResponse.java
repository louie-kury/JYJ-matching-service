package com.louiekury.matching.request.adapter.in.web.dto.response;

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

    private final UUID requestId;
    private final String status;
    private final Instant requestedAt;
    private final Instant expiresAt;
    private final long elapsedSeconds;
    private final UUID veterinarianId;
    private final UUID hospitalId;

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
