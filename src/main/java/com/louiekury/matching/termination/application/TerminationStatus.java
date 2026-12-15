package com.louiekury.matching.termination.application;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record TerminationStatus(@Schema(description = "종료 작업 ID") String actionId, @Schema(description = "실제 상담 ID") String consultationId, @Schema(description = "종료 작업 상태") String status, @Schema(description = "종료 요청 시각") Instant requestedAt,
                                @Schema(description = "종료 처리 완료 시각") Instant finishedAt, @Schema(description = "실패 코드") String failureCode) {}
