package com.louiekury.matching.request.application;

import java.util.Optional;
import java.util.UUID;

public interface MatchingRequestStore {
    MatchingRequest createOrGet(MatchingRequestInput input);
    Optional<MatchingRequest> find(UUID caregiverId, UUID requestId);
    boolean cancel(UUID caregiverId, UUID requestId);
    boolean expire(UUID requestId);
    boolean assign(UUID requestId, UUID veterinarianId, UUID hospitalId);
}
