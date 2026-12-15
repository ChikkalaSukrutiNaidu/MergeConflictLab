package com.mergeconflictlab.dto;

/**
 * Simple JSON response for actions such as deleting a repository registration.
 */
public record ApiMessageResponse(
        String message,
        Long id
) {
}
