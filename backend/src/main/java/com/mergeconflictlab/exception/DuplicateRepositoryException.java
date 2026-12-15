package com.mergeconflictlab.exception;

/**
 * Thrown when attempting to register a local Git repository path that is already registered.
 */
public class DuplicateRepositoryException extends RuntimeException {

    public DuplicateRepositoryException(String message) {
        super(message);
    }
}
