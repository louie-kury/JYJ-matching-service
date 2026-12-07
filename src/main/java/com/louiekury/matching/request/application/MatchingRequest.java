package com.louiekury.matching.request.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MatchingRequest(UUID id, UUID caregiverId, UUID petId, UUID medicalSubjectId,
    String idempotencyKey, String channel, boolean emergency, BigDecimal latitude,
    BigDecimal longitude, String symptom, List<UUID> mediaIds, String status,
    Instant requestedAt, Instant expiresAt, UUID veterinarianId, UUID hospitalId) {
}
