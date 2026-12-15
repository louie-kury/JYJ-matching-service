package com.louiekury.matching.request.adapter.in.web.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@Builder(access = AccessLevel.PRIVATE)
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MedicalSubjectResponseDto {
    @Schema(description = "진료 과목 ID")
    private final String medicalSubjectId;
    @Schema(description = "진료 과목 이름")
    private final String name;

    public static MedicalSubjectResponseDto from(MedicalSubjectResult result) {
        return MedicalSubjectResponseDto.builder()
            .medicalSubjectId(result.getMedicalSubjectId())
            .name(result.getName())
            .build();
    }
}
