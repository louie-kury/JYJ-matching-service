package com.louiekury.matching.termination.application;

import java.util.UUID;

public interface TerminationStore {
    TerminationAcceptance terminate(UUID accountId, UUID consultationId, String key);
    TerminationStatus status(UUID accountId, UUID consultationId, UUID actionId);
}
