package com.mergeconflictlab.dto;

/**
 * Request body for POST /api/repositories.
 */
public record RegisterRepositoryRequest(
        String name,
        String localPath
) {
}
