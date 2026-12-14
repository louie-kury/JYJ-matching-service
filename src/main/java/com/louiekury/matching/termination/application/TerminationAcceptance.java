package com.louiekury.matching.termination.application;

import java.time.Instant;

public record TerminationAcceptance(String actionId, String consultationId, String status, Instant requestedAt) {}
