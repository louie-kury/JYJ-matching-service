package com.louiekury.matching.request.application.port.in.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class MedicalSubjectResult {
    private final String medicalSubjectId;
    private final String name;
}
