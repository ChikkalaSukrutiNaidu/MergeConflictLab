package com.mergeconflictlab.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when conflict detection input or repository state prevents running merge detection.
 */
public class ConflictDetectionException extends RuntimeException {

    private final HttpStatus status;

    public ConflictDetectionException(String message) {
        this(message, HttpStatus.BAD_REQUEST);
    }

    public ConflictDetectionException(String message, HttpStatus status) {
        super(message);
        this.status = status != null ? status : HttpStatus.BAD_REQUEST;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
