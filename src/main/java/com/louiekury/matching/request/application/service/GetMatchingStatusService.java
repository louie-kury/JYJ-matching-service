package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetMatchingStatusUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchingRequestStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetMatchingStatusService implements GetMatchingStatusUseCase {

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestStore matchingRequests;

    @Override
    @Transactional
    public MatchingRequest getMatchingStatus(String authorization, UUID requestId) {
        UUID caregiverId = verifier.authenticate(authorization);
        MatchingRequest request = matchingRequests.findForUpdate(caregiverId, requestId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "매칭 요청을 찾을 수 없습니다."));
        if ("MATCHING".equals(request.getStatus()) && matchingRequests.expire(requestId)) {
            return matchingRequests.find(caregiverId, requestId)
                .orElseThrow(() -> new IllegalStateException("Locked matching request disappeared"));
        }
        return request;
    }
}
