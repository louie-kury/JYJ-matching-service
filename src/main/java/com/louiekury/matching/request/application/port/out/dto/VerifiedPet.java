package com.louiekury.matching.request.application.port.out.dto;

import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class VerifiedPet {
    private final UUID caregiverId;
    private final String petName;
}
