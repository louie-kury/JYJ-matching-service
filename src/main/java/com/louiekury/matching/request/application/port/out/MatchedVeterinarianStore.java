package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
import java.util.Optional;

public interface MatchedVeterinarianStore {
    Optional<MatchedVeterinarianInfo> find(String veterinarianId, String hospitalId);
}
