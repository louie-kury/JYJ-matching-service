package com.louiekury.matching.request.application;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchingRequestService {
    private final MatchingRequestStore store;

    public MatchingRequestService(MatchingRequestStore store) { this.store = store; }

    @Transactional
    public MatchingRequest create(MatchingRequestInput input) {
        Objects.requireNonNull(input);
        Objects.requireNonNull(input.caregiverId());
        Objects.requireNonNull(input.petId());
        Objects.requireNonNull(input.medicalSubjectId());
        if (input.idempotencyKey() == null || input.idempotencyKey().isBlank() || input.idempotencyKey().length() > 128)
            throw new IllegalArgumentException("Invalid idempotency key");
        if (!"CHAT".equals(input.channel()) && !"VIDEO".equals(input.channel()))
            throw new IllegalArgumentException("Invalid channel");
        validateCoordinate(input.latitude(), 90);
        validateCoordinate(input.longitude(), 180);
        if (input.symptom() != null && input.symptom().length() > 200)
            throw new IllegalArgumentException("Symptom exceeds 200 characters");
        if (input.mediaIds() == null || input.mediaIds().stream().anyMatch(Objects::isNull)
            || input.mediaIds().stream().distinct().count() != input.mediaIds().size())
            throw new IllegalArgumentException("Invalid media IDs");
        return store.createOrGet(input);
    }

    private void validateCoordinate(BigDecimal value, int max) {
        if (value == null || value.scale() > 6 || value.abs().compareTo(BigDecimal.valueOf(max)) > 0)
            throw new IllegalArgumentException("Invalid coordinate");
    }

    @Transactional(readOnly = true)
    public Optional<MatchingRequest> find(UUID caregiverId, UUID requestId) {
        return store.find(Objects.requireNonNull(caregiverId), Objects.requireNonNull(requestId));
    }

    @Transactional
    public boolean cancel(UUID caregiverId, UUID requestId) {
        return store.cancel(Objects.requireNonNull(caregiverId), Objects.requireNonNull(requestId));
    }

    @Transactional
    public boolean expire(UUID requestId) { return store.expire(Objects.requireNonNull(requestId)); }

    @Transactional
    public boolean assign(UUID requestId, UUID veterinarianId, UUID hospitalId) {
        return store.assign(Objects.requireNonNull(requestId), Objects.requireNonNull(veterinarianId), Objects.requireNonNull(hospitalId));
    }
}
