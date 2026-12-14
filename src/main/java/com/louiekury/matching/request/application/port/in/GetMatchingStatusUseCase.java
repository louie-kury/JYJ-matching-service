package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import java.util.UUID;

public interface GetMatchingStatusUseCase {
    MatchingRequest getMatchingStatus(String authorization, UUID requestId);
}
