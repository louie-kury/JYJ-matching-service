package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetMatchingRequestDetailUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetMatchingRequestDetailService implements GetMatchingRequestDetailUseCase {

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestService matchingRequests;

    @Override
    public MatchingRequest get(String authorization, String requestId) {
        UUID caregiverId = verifier.authenticate(authorization);
        UUID id;
        try {
            id = UUID.fromString(requestId);
            if (!id.toString().equalsIgnoreCase(requestId)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        return matchingRequests.findForDetail(caregiverId, id)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "상담 요청을 찾을 수 없습니다."));
    }
}
