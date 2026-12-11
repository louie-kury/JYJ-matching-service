package com.louiekury.matching.request.application.port.in.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ConsultationListItem {

    private final UUID requestId;
    private final UUID petId;
    private final String petName;
    private final String petNameAvailability;
    private final String status;
    private final String channel;
    private final Instant requestedAt;
    private final UUID veterinarianId;
    private final UUID hospitalId;
}
