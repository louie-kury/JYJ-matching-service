package com.louiekury.matching.connection.application;

public interface CreateConnectionUseCase {
    ConnectionResult create(String authorization, String requestId, String idempotencyKey);
}
