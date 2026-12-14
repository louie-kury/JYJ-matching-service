package com.louiekury.matching.request.application.port.out;

import com.louiekury.matching.request.application.port.in.dto.MatchingRequest;
import com.louiekury.matching.request.application.port.in.dto.MatchingRequestInput;

import java.util.Optional;
import java.util.UUID;

public interface MatchingRequestStore {
    MatchingRequest createOrGet(MatchingRequestInput input);
    Optional<MatchingRequest> find(UUID caregiverId, UUID requestId);
    Optional<MatchingRequest> findForDetail(UUID caregiverId, UUID requestId);
    Optional<MatchingRequest> findForStream(UUID caregiverId, UUID requestId);
    Optional<MatchingRequest> findForUpdate(UUID caregiverId, UUID requestId);
    boolean cancel(UUID caregiverId, UUID requestId);
    boolean expire(UUID requestId);
    boolean assign(UUID requestId, UUID veterinarianId, UUID hospitalId);
}
