package com.louiekury.matching.request.application.service;

import com.louiekury.matching.request.application.port.in.GetMatchedVeterinarianUseCase;
import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.out.ConsultationRequestVerifier;
import com.louiekury.matching.request.application.port.out.MatchedVeterinarianStore;
import com.louiekury.matching.shared.exception.BusinessException;
import com.louiekury.matching.shared.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetMatchedVeterinarianService implements GetMatchedVeterinarianUseCase {

    private final ConsultationRequestVerifier verifier;
    private final MatchingRequestService matchingRequests;
    private final MatchedVeterinarianStore veterinarians;

    @Override
    public MatchedVeterinarianInfo get(String authorization, String requestId) {

        UUID caregiverId = verifier.authenticate(authorization);

        UUID id;

        try {
            id = UUID.fromString(requestId);
            if (!id.toString().equalsIgnoreCase(requestId)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }

        MatchingRequest request = matchingRequests.find(caregiverId, id)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "상담 요청을 찾을 수 없습니다."));

        if (!"MATCHED".equals(request.getStatus())) throw new BusinessException(ErrorCode.STATE_CONFLICT);

        if (request.getVeterinarianId() == null || request.getHospitalId() == null) {
            throw new IllegalStateException("Matched request has missing assignment");
        }

        return veterinarians.find(request.getVeterinarianId(), request.getHospitalId())
            .orElseThrow(() -> new BusinessException(ErrorCode.UPSTREAM_UNAVAILABLE));
    }
}
