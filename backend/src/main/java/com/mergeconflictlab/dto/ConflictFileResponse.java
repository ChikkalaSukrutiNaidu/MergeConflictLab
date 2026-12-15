package com.mergeconflictlab.dto;

/**
 * Public API representation of a conflicted file in a detection session.
 */
public record ConflictFileResponse(
        Long id,
        Long sessionId,
        String relativePath,
        String conflictType,
        String resolutionStatus
) {
}
