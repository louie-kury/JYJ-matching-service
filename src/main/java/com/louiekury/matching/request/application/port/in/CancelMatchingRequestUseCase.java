package com.louiekury.matching.request.application.port.in;

import java.util.UUID;

public interface CancelMatchingRequestUseCase {
    boolean cancel(String authorization, UUID requestId);
}
