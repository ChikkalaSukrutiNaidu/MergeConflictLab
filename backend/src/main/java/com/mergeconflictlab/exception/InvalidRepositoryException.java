package com.mergeconflictlab.exception;

/**
 * Thrown when a supplied repository name, path, or directory is invalid or not a Git repository.
 */
public class InvalidRepositoryException extends RuntimeException {

    public InvalidRepositoryException(String message) {
        super(message);
    }
}
