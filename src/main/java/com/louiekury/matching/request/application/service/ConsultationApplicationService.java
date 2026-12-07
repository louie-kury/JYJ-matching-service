package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.ApplyConsultationUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ConsultationApplicationService implements ApplyConsultationUseCase {

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestService matchingRequests;

    @Override
    public MatchingRequest apply(String authorization, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom) {

        UUID caregiverId = Objects.requireNonNull(verifier.verify(authorization, petId, medicalSubjectId));

        return matchingRequests.create(MatchingRequestInput.of(caregiverId, petId, medicalSubjectId,
            idempotencyKey, channel, emergency, latitude, longitude, symptom, List.of()));
    }
}
