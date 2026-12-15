package com.mergeconflictlab.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Read-only Git inspection snapshot returned by GitService.
 */
public record GitInspectionResult(
        String normalizedPath,
        String currentBranch,
        String status,
        List<String> localBranches,
        List<String> workingTreeChanges,
        LocalDateTime checkedAt
) {
}
