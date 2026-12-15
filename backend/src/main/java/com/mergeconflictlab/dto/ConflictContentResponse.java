
package com.mergeconflictlab.dto;

/**
 * Contains the three versions of a file involved in a Git merge conflict.
 */
public record ConflictContentResponse(
        Long sessionId,
        Long fileId,
        String filePath,
        String conflictType,
        String resolutionStatus,
        String baseContent,
        String targetContent,
        String sourceContent,
        String workingContent
) {
}
