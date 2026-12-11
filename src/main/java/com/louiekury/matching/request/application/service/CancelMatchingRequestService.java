package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.CancelMatchingRequestUseCase;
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
public class CancelMatchingRequestService implements CancelMatchingRequestUseCase {

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestStore matchingRequests;

    @Override
    @Transactional
    public boolean cancel(String authorization, UUID requestId) {

        UUID caregiverId = verifier.authenticate(authorization);

        var request = matchingRequests.findForUpdate(caregiverId, requestId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "매칭 요청을 찾을 수 없습니다."));

        if ("CANCELLED".equals(request.getStatus())) {
            return true;
        }

        if (!"MATCHING".equals(request.getStatus())) {
            return false;
        }

        if (matchingRequests.cancel(caregiverId, requestId)) {
            return true;
        }

        // Return the conflict after the transaction commits the expiration update.
        if (!matchingRequests.expire(requestId)) {
            throw new IllegalStateException("Unable to cancel or expire locked matching request");
        }

        return false;
    }
}
