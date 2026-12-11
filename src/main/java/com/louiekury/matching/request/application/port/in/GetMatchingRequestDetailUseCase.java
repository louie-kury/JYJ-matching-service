package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;

public interface GetMatchingRequestDetailUseCase {
    MatchingRequest get(String authorization, String requestId);
}
