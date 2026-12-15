package com.louiekury.matching.request.application.port.in.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ConsultationListItem {

    @Schema(description = "매칭 요청 ID")
    private final UUID requestId;
    @Schema(description = "반려동물 ID")
    private final UUID petId;
    @Schema(description = "신청 시 저장된 반려동물 이름")
    private final String petName;
    @Schema(description = "반려동물 이름 제공 여부")
    private final String petNameAvailability;
    @Schema(description = "매칭 요청 상태")
    private final String status;
    @Schema(description = "상담 방식")
    private final String channel;
    @Schema(description = "요청 시각")
    private final Instant requestedAt;
    @Schema(description = "배정된 수의사 ID")
    private final String veterinarianId;
    @Schema(description = "배정된 병원 ID")
    private final String hospitalId;
}
