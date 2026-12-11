package com.louiekury.matching.request.adapter.in.web.dto.response;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MatchingRequestDetailResponse {

    private final UUID requestId;
    private final UUID petId;
    private final UUID medicalSubjectId;
    private final String channel;
    private final boolean emergency;
    private final BigDecimal latitude;
    private final BigDecimal longitude;
    private final String symptom;
    private final String status;
    private final Instant requestedAt;
    private final Instant expiresAt;
    private final UUID veterinarianId;
    private final UUID hospitalId;
    private final String petName;
    private final String petNameAvailability;

    public static MatchingRequestDetailResponse from(MatchingRequest request) {
        return new MatchingRequestDetailResponse(
            request.getId(), request.getPetId(), request.getMedicalSubjectId(), request.getChannel(),
            request.isEmergency(), request.getLatitude(), request.getLongitude(), request.getSymptom(),
            request.getStatus(), request.getRequestedAt(), request.getExpiresAt(),
            request.getVeterinarianId(), request.getHospitalId(), request.getPetName(),
            request.getPetName() == null ? "UNAVAILABLE" : "AVAILABLE");
    }
}
