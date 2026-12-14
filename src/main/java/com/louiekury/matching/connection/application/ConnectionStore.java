package com.louiekury.matching.connection.application;

import java.util.UUID;

public interface ConnectionStore {
    ConnectionRoom createOrGet(UUID accountId, UUID requestId, String idempotencyKey);

    void ensureChatOpen(UUID accountId, UUID requestId, ConnectionRoom room);
}
