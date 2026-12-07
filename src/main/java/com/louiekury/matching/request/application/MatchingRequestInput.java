package com.louiekury.matching.request.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record MatchingRequestInput(UUID caregiverId, UUID petId, UUID medicalSubjectId,
    String idempotencyKey, String channel, boolean emergency, BigDecimal latitude,
    BigDecimal longitude, String symptom, List<UUID> mediaIds) {
}
