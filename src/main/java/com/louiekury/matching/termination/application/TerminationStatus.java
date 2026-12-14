package com.louiekury.matching.termination.application;

import java.time.Instant;

public record TerminationStatus(String actionId, String consultationId, String status, Instant requestedAt,
                                Instant finishedAt, String failureCode) {}
