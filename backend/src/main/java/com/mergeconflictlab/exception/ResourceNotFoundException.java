package com.mergeconflictlab.exception;

/**
 * Thrown when a requested entity (such as a registered repository) does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
