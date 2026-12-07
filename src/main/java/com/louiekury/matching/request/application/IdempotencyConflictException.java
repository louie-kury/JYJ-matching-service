package com.louiekury.matching.request.application;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException() { super("Idempotency key conflicts with an existing request"); }
}
