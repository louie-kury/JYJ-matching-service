package com.louiekury.matching.request.adapter.in.web.dto.response;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@Builder(access = AccessLevel.PRIVATE)
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class MedicalSubjectResponseDto {
    private final String medicalSubjectId;
    private final String name;

    public static MedicalSubjectResponseDto from(MedicalSubjectResult result) {
        return MedicalSubjectResponseDto.builder()
            .medicalSubjectId(result.getMedicalSubjectId())
            .name(result.getName())
            .build();
    }
}
