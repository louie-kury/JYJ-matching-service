package com.louiekury.matching.request.application.port.in.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@Getter
@EqualsAndHashCode
@ToString
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
@Builder(access = AccessLevel.PRIVATE)
public class MatchingRequest {

    private final UUID id;
    private final UUID caregiverId;
    private final UUID petId;
    private final UUID medicalSubjectId;
    private final String idempotencyKey;
    private final String channel;
    private final boolean emergency;
    private final BigDecimal latitude;
    private final BigDecimal longitude;
    private final String symptom;
    private final List<UUID> mediaIds;
    private final String status;
    private final Instant requestedAt;
    private final Instant expiresAt;
    private final String veterinarianId;
    private final String hospitalId;
    private final String petName;

    public static MatchingRequest of(
        UUID id,
        UUID caregiverId,
        UUID petId,
        UUID medicalSubjectId,
        String idempotencyKey,
        String channel,
        boolean emergency,
        BigDecimal latitude,
        BigDecimal longitude,
        String symptom,
        List<UUID> mediaIds,
        String status,
        Instant requestedAt,
        Instant expiresAt,
        String veterinarianId,
        String hospitalId
    ) {
        return of(id, caregiverId, petId, medicalSubjectId, idempotencyKey, channel, emergency,
            latitude, longitude, symptom, mediaIds, status, requestedAt, expiresAt, veterinarianId, hospitalId, null);
    }

    public static MatchingRequest of(
        UUID id, UUID caregiverId, UUID petId, UUID medicalSubjectId, String idempotencyKey,
        String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom,
        List<UUID> mediaIds, String status, Instant requestedAt, Instant expiresAt,
        String veterinarianId, String hospitalId, String petName
    ) {
        return new MatchingRequest(
            id,
            caregiverId,
            petId,
            medicalSubjectId,
            idempotencyKey,
            channel,
            emergency,
            latitude,
            longitude,
            symptom,
            mediaIds,
            status,
            requestedAt,
            expiresAt,
            veterinarianId,
            hospitalId,
            petName);
    }
}
