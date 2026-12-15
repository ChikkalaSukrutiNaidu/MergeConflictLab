package com.mergeconflictlab.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * API representation of a registered Git repository and its inspected metadata.
 */
public record RepositoryResponse(
        Long id,
        String name,
        String localPath,
        String currentBranch,
        String status,
        List<String> localBranches,
        List<String> workingTreeChanges,
        LocalDateTime createdAt,
        LocalDateTime lastCheckedAt
) {
}
