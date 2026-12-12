package com.louiekury.matching.request.application.port.in;

import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;

public interface GetMatchedVeterinarianUseCase {
    MatchedVeterinarianInfo get(String authorization, String requestId);
}
