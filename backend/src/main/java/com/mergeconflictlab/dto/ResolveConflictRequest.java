
package com.mergeconflictlab.dto;

/**
 * Request containing the user's manually resolved file content.
 */
public record ResolveConflictRequest(
        String resolvedContent
) {
}
