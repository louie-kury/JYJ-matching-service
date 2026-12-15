package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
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

    @Schema(description = "매칭 요청 ID")
    private final UUID requestId;
    @Schema(description = "반려동물 ID")
    private final UUID petId;
    @Schema(description = "진료 과목 ID")
    private final UUID medicalSubjectId;
    @Schema(description = "상담 방식")
    private final String channel;
    @Schema(description = "응급 여부")
    private final boolean emergency;
    @Schema(description = "신청 위치의 위도")
    private final BigDecimal latitude;
    @Schema(description = "신청 위치의 경도")
    private final BigDecimal longitude;
    @Schema(description = "신청한 증상 설명")
    private final String symptom;
    @Schema(description = "매칭 요청 상태")
    private final String status;
    @Schema(description = "요청 시각")
    private final Instant requestedAt;
    @Schema(description = "요청 만료 시각")
    private final Instant expiresAt;
    @Schema(description = "배정된 수의사 ID")
    private final String veterinarianId;
    @Schema(description = "배정된 병원 ID")
    private final String hospitalId;
    @Schema(description = "신청 시 저장된 반려동물 이름. 정보가 없으면 null")
    private final String petName;
    @Schema(description = "반려동물 이름 제공 여부: AVAILABLE 또는 UNAVAILABLE")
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
