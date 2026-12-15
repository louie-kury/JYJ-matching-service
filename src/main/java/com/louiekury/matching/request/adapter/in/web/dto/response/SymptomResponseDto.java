package com.louiekury.matching.request.adapter.in.web.dto.response;

import com.louiekury.matching.request.application.port.in.dto.MedicalSubjectResult;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@Builder(access = AccessLevel.PRIVATE)
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class SymptomResponseDto {
    private final String name;

    public static SymptomResponseDto from(MedicalSubjectResult result) {
        return SymptomResponseDto.builder().name(result.getName()).build();
    }
}
