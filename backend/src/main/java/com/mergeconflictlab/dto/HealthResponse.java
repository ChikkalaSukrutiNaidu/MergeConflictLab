package com.mergeconflictlab.dto;

import java.time.Instant;

/**
 * Structured response payload returned by GET /api/health.
 */
public record HealthResponse(
        String status,
        String application,
        String database,
        String databaseName,
        String message,
        Instant timestamp
) {
}
