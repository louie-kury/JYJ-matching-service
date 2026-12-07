package com.louiekury.matching.request.adapter.out.client;

import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;

import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class UnavailableConsultationRequestVerifier implements ConsultationRequestVerifier {
    @Override
    public UUID verify(String authorization, UUID petId, UUID medicalSubjectId) {
        // 외부 인증, 반려동물 소유권, 진료 과목 연동 계약은 아직 준비되지 않았습니다.
        throw new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE);
    }
}
