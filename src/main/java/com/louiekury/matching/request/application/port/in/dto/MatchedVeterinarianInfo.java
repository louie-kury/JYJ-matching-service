package com.louiekury.matching.request.application.port.in.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class MatchedVeterinarianInfo {

    @Schema(description = "배정된 수의사 ID")
    private final UUID veterinarianId;
    @Schema(description = "현재 표시 이름")
    private final String name;
    @Schema(description = "배정 당시 병원의 현재 정보")
    private final Hospital hospital;

    @Getter
    @RequiredArgsConstructor
    public static class Hospital {
        @Schema(description = "병원 ID")
        private final UUID hospitalId;
        @Schema(description = "현재 표시 이름")
        private final String name;
    }
}
