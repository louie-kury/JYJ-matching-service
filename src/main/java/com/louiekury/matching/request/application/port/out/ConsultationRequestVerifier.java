package com.louiekury.matching.request.application.port.out;

import java.util.UUID;
import com.louiekury.matching.request.application.port.out.dto.VerifiedPet;

/** 반려동물 소유권을 검증한 뒤 인증된 보호자를 반환합니다. */
public interface ConsultationRequestVerifier {
    UUID authenticate(String authorization);
    VerifiedPet verify(String authorization, UUID petId, UUID medicalSubjectId);
}
