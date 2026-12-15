package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.ApplyConsultationUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MedicalSubjectExistsPort;
import com.louiekury.matching.request.application.port.out.SymptomCatalogPort;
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

    static final String ALL_SUBJECTS = "전체";

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestService matchingRequests;
    private final MedicalSubjectExistsPort medicalSubjects;
    private final SymptomCatalogPort symptoms;

    @Override
    public MatchingRequest apply(String authorization, UUID petId, UUID medicalSubjectId, String idempotencyKey, String channel, boolean emergency, BigDecimal latitude, BigDecimal longitude, String symptom, String preference) {

        var verifiedPet = Objects.requireNonNull(verifier.verify(authorization, petId, medicalSubjectId));
        UUID caregiverId = Objects.requireNonNull(verifiedPet.getCaregiverId());
        String petName = Objects.requireNonNull(verifiedPet.getPetName());
        UUID subjectId = medicalSubjectId == null ? medicalSubjects.idOfName(ALL_SUBJECTS) : medicalSubjectId;

        if (subjectId == null || (medicalSubjectId != null && !medicalSubjects.exists(subjectId))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                medicalSubjectId == null ? "전체 진료과목을 찾지 못했습니다." : "존재하지 않는 진료 과목입니다.");
        }
        if (symptoms.count() == 0 && (symptom == null || symptom.isBlank())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "증상을 메모로 입력해 주세요.");
        }

        return matchingRequests.create(MatchingRequestInput.of(caregiverId, petId, subjectId,
            idempotencyKey, channel, emergency, latitude, longitude, symptom, List.of(), petName, preferenceOf(preference)));
    }

    private static String preferenceOf(String preference) {
        if (preference == null || preference.isBlank() || "DISTANCE".equals(preference)) return null;
        if ("RATING".equals(preference)) return "RATING";
        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "추천 기준을 확인해 주세요.");
    }
}
