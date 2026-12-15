package com.mergeconflictlab.dto;

/**
 * Request payload for POST /api/conflicts/detect.
 */
public record DetectConflictRequest(
        Long repositoryId,
        String targetBranch,
        String sourceBranch
) {
}
