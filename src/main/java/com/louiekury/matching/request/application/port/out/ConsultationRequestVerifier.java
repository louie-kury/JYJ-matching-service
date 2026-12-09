package com.louiekury.matching.request.application.port.out;

import java.util.UUID;

/** 반려동물 소유권과 진료 과목 유효성을 검증한 뒤 인증된 보호자를 반환합니다. */
public interface ConsultationRequestVerifier {
    UUID authenticate(String authorization);
    UUID verify(String authorization, UUID petId, UUID medicalSubjectId);
}
