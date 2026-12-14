package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchingRequestService {

    private final MatchingRequestStore store;

    @Transactional
    public MatchingRequest create(MatchingRequestInput input) {

        Objects.requireNonNull(input);
        Objects.requireNonNull(input.getCaregiverId());
        Objects.requireNonNull(input.getPetId());
        Objects.requireNonNull(input.getMedicalSubjectId());

        if (input.getIdempotencyKey() == null || input.getIdempotencyKey().isBlank() || input.getIdempotencyKey().length() > 128)
            throw new IllegalArgumentException("Invalid idempotency key");
        if (!"CHAT".equals(input.getChannel()) && !"VIDEO".equals(input.getChannel()))
            throw new IllegalArgumentException("Invalid channel");
        validateCoordinate(input.getLatitude(), 90);
        validateCoordinate(input.getLongitude(), 180);
        if (input.getSymptom() != null && input.getSymptom().length() > 200)
            throw new IllegalArgumentException("Symptom exceeds 200 characters");
        if (input.getMediaIds() == null || input.getMediaIds().stream().anyMatch(Objects::isNull)
            || input.getMediaIds().stream().distinct().count() != input.getMediaIds().size())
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

    @Transactional(readOnly = true)
    public Optional<MatchingRequest> findForDetail(UUID caregiverId, UUID requestId) {
        return store.findForDetail(Objects.requireNonNull(caregiverId), Objects.requireNonNull(requestId));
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
