package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.MatchedVeterinarianInfo;
import java.util.Optional;
import java.util.UUID;

public interface MatchedVeterinarianStore {
    Optional<MatchedVeterinarianInfo> find(UUID veterinarianId, UUID hospitalId);
}
