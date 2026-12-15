package com.mergeconflictlab.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when executing a read-only Git CLI command fails or times out.
 */
public class GitCommandException extends RuntimeException {

    private final HttpStatus status;

    public GitCommandException(String message) {
        this(message, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    public GitCommandException(String message, HttpStatus status) {
        super(message);
        this.status = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
