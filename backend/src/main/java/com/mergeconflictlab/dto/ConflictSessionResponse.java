package com.mergeconflictlab.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Public API representation of a conflict detection session.
 * Intentionally omits internal temporary workspace filesystem paths.
 */
public record ConflictSessionResponse(
        Long id,
        Long repositoryId,
        String repositoryName,
        String targetBranch,
        String sourceBranch,
        String sessionStatus,
        String detectionResult,
        int conflictCount,
        boolean workspaceActive,
        LocalDateTime createdAt,
        List<ConflictFileResponse> files
) {
}
