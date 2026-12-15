package com.louiekury.matching.request.adapter.in.web.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ConsultationRequestBody {

    @NotNull
    @Schema(description = "상담을 신청할 반려동물 ID")
    private UUID petId;

    @Schema(description = "선택 진료 과목 ID. 생략 시 전체 진료과목")
    private UUID medicalSubjectId;

    @Pattern(regexp = "DISTANCE|RATING")
    @Schema(description = "선택 추천 기준: DISTANCE(거리순) 또는 RATING(평점순). 생략 시 거리순")
    private String preference;

    @NotNull
    @Schema(description = "응급 여부")
    private Boolean isEmergency;

    @NotBlank @Pattern(regexp = "CHAT|VIDEO")
    @Schema(description = "상담 방식: CHAT 또는 VIDEO")
    private String channel;

    @Size(max = 200)
    @Schema(description = "증상 메모. 최대 200자. 증상 목록이 비어 있으면 필수")
    private String symptom;

    @NotNull @Valid
    @Schema(description = "상담 신청 위치")
    private Location location;

    @Size(max = 0)
    @Schema(description = "첨부 미디어 ID 목록. 현재 첨부는 지원하지 않아 생략하거나 빈 목록만 허용")
    private List<UUID> mediaIds;

    @Getter
    @NoArgsConstructor
    public static class Location {
        @NotNull @Digits(integer = 3, fraction = 6) @DecimalMin("-90") @DecimalMax("90")
        @Schema(description = "위도. -90~90, 소수점 이하 최대 6자리")
        private BigDecimal latitude;
        @NotNull @Digits(integer = 3, fraction = 6) @DecimalMin("-180") @DecimalMax("180")
        @Schema(description = "경도. -180~180, 소수점 이하 최대 6자리")
        private BigDecimal longitude;
    }
}
