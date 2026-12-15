package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import java.math.BigDecimal;
import java.util.UUID;

public interface ApplyConsultationUseCase {
    MatchingRequest apply(String authorization, UUID petId, UUID medicalSubjectId,
        String idempotencyKey, String channel, boolean emergency, BigDecimal latitude,
        BigDecimal longitude, String symptom, String preference);
}
