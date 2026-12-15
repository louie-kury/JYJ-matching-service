package com.louiekury.matching.request.application.port.in.dto;

import java.math.BigDecimal;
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
public class MatchingRequestInput {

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
    private final String petName;
    private final String preference;

    public static MatchingRequestInput of(UUID caregiverId, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom, List<UUID> mediaIds) {
        return of(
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
            null
        );
    }

    public static MatchingRequestInput of(UUID caregiverId, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom, List<UUID> mediaIds, String petName) {
        return of(caregiverId, petId, medicalSubjectId, idempotencyKey, channel, emergency, latitude, longitude, symptom, mediaIds, petName, null);
    }

    public static MatchingRequestInput of(UUID caregiverId, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom, List<UUID> mediaIds, String petName, String preference) {
        return new MatchingRequestInput(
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
            petName,
            preference
        );
    }
}
