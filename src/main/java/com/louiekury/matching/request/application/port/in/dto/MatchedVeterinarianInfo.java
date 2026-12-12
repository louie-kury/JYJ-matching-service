package com.louiekury.matching.request.application.port.in.dto;

import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class MatchedVeterinarianInfo {

    private final UUID veterinarianId;
    private final String name;
    private final Hospital hospital;

    @Getter
    @RequiredArgsConstructor
    public static class Hospital {
        private final UUID hospitalId;
        private final String name;
    }
}
