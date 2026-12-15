package com.mergeconflictlab.controller;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ConflictFileResponse;
import com.mergeconflictlab.dto.ConflictSessionResponse;
import com.mergeconflictlab.dto.DetectConflictRequest;
import com.mergeconflictlab.service.ConflictDetectionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for running isolated merge conflict detection and viewing detection sessions.
 */
@RestController
@RequestMapping("/api/conflicts")
public class ConflictController {

    private final ConflictDetectionService conflictDetectionService;

    public ConflictController(ConflictDetectionService conflictDetectionService) {
        this.conflictDetectionService = conflictDetectionService;
    }

    @PostMapping("/detect")
    public ResponseEntity<ConflictSessionResponse> detectConflicts(
            @RequestBody DetectConflictRequest request
    ) {
        ConflictSessionResponse created = conflictDetectionService.detectConflicts(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ConflictSessionResponse>> listSessions(
            @RequestParam(required = false) Long repositoryId
    ) {
        return ResponseEntity.ok(conflictDetectionService.listSessions(repositoryId));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<ConflictSessionResponse> getSession(@PathVariable Long sessionId) {
        return ResponseEntity.ok(conflictDetectionService.getSession(sessionId));
    }

    @GetMapping("/{sessionId}/files")
    public ResponseEntity<List<ConflictFileResponse>> getSessionFiles(@PathVariable Long sessionId) {
        return ResponseEntity.ok(conflictDetectionService.getSessionFiles(sessionId));
    }

    @GetMapping("/{sessionId}/files/{fileId}")
    public ResponseEntity<ConflictFileResponse> getSessionFile(
            @PathVariable Long sessionId,
            @PathVariable Long fileId
    ) {
        return ResponseEntity.ok(conflictDetectionService.getSessionFile(sessionId, fileId));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<ApiMessageResponse> deleteSession(@PathVariable Long sessionId) {
        return ResponseEntity.ok(conflictDetectionService.deleteSession(sessionId));
    }
}
