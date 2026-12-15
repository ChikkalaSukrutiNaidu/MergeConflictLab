package com.mergeconflictlab.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.Map;

/**
 * Provides consistent JSON error responses across REST controllers without exposing stack traces.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException ex) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
    }

    @ExceptionHandler(InvalidRepositoryException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidRepository(InvalidRepositoryException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "Invalid Repository", ex.getMessage());
    }

    @ExceptionHandler(DuplicateRepositoryException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateRepository(DuplicateRepositoryException ex) {
        return buildErrorResponse(HttpStatus.CONFLICT, "Duplicate Repository", ex.getMessage());
    }

    @ExceptionHandler(GitCommandException.class)
    public ResponseEntity<Map<String, Object>> handleGitCommand(GitCommandException ex) {
        return buildErrorResponse(ex.getStatus(), "Git Command Error", ex.getMessage());
    }

    @ExceptionHandler(ConflictDetectionException.class)
    public ResponseEntity<Map<String, Object>> handleConflictDetection(ConflictDetectionException ex) {
        return buildErrorResponse(ex.getStatus(), "Conflict Detection Error", ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "Malformed Request", "Request body must be valid JSON.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedException(Exception ex) {
        return buildErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected server error occurred."
        );
    }

    private ResponseEntity<Map<String, Object>> buildErrorResponse(
            HttpStatus status,
            String error,
            String message
    ) {
        Map<String, Object> body = Map.of(
                "timestamp", Instant.now().toString(),
                "status", status.value(),
                "error", error,
                "message", message != null && !message.isBlank() ? message : error
        );
        return ResponseEntity.status(status).body(body);
    }
}
