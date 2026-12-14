package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.ApplyConsultationUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MedicalSubjectExistsPort;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;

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
    private final MedicalSubjectExistsPort medicalSubjects;

    @Override
    public MatchingRequest apply(String authorization, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom) {

        var verifiedPet = Objects.requireNonNull(verifier.verify(authorization, petId, medicalSubjectId));
        UUID caregiverId = Objects.requireNonNull(verifiedPet.getCaregiverId());
        String petName = Objects.requireNonNull(verifiedPet.getPetName());

        if (!medicalSubjects.exists(medicalSubjectId)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "존재하지 않는 진료 과목입니다.");
        }

        return matchingRequests.create(MatchingRequestInput.of(caregiverId, petId, medicalSubjectId,
            idempotencyKey, channel, emergency, latitude, longitude, symptom, List.of(), petName));
    }
}
