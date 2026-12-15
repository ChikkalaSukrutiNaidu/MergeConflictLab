
package com.mergeconflictlab.controller;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ConflictContentResponse;
import com.mergeconflictlab.dto.ConflictFileResponse;
import com.mergeconflictlab.dto.ConflictSessionResponse;
import com.mergeconflictlab.dto.DetectConflictRequest;
import com.mergeconflictlab.dto.ResolveConflictRequest;

import com.mergeconflictlab.service.ConflictContentService;
import com.mergeconflictlab.service.ConflictDetectionService;
import com.mergeconflictlab.service.ConflictResolutionService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for merge conflict detection and resolution.
 */
@RestController
@RequestMapping("/api/conflicts")
public class ConflictController {

    private final ConflictDetectionService conflictDetectionService;
    private final ConflictContentService conflictContentService;
    private final ConflictResolutionService conflictResolutionService;

    public ConflictController(
            ConflictDetectionService conflictDetectionService,
            ConflictContentService conflictContentService,
            ConflictResolutionService conflictResolutionService) {

        this.conflictDetectionService = conflictDetectionService;
        this.conflictContentService = conflictContentService;
        this.conflictResolutionService = conflictResolutionService;
    }

    @PostMapping("/detect")
    public ResponseEntity<ConflictSessionResponse> detectConflicts(
            @RequestBody DetectConflictRequest request) {

        ConflictSessionResponse created =
                conflictDetectionService.detectConflicts(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ConflictSessionResponse>> listSessions(
            @RequestParam(required = false) Long repositoryId) {

        return ResponseEntity.ok(
                conflictDetectionService.listSessions(repositoryId));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<ConflictSessionResponse> getSession(
            @PathVariable Long sessionId) {

        return ResponseEntity.ok(
                conflictDetectionService.getSession(sessionId));
    }

    @GetMapping("/{sessionId}/files")
    public ResponseEntity<List<ConflictFileResponse>> getSessionFiles(
            @PathVariable Long sessionId) {

        return ResponseEntity.ok(
                conflictDetectionService.getSessionFiles(sessionId));
    }

    @GetMapping("/{sessionId}/files/{fileId}")
    public ResponseEntity<ConflictFileResponse> getSessionFile(
            @PathVariable Long sessionId,
            @PathVariable Long fileId) {

        return ResponseEntity.ok(
                conflictDetectionService.getSessionFile(sessionId, fileId));
    }

    @GetMapping("/{sessionId}/files/{fileId}/content")
    public ResponseEntity<ConflictContentResponse> getConflictContent(
            @PathVariable Long sessionId,
            @PathVariable Long fileId) {

        return ResponseEntity.ok(
                conflictContentService.getConflictContent(sessionId, fileId));
    }

    @PutMapping("/{sessionId}/files/{fileId}/resolve")
    public ResponseEntity<ApiMessageResponse> resolveConflict(
            @PathVariable Long sessionId,
            @PathVariable Long fileId,
            @RequestBody ResolveConflictRequest request) {

        return ResponseEntity.ok(
                conflictResolutionService.resolveConflict(
                        sessionId, fileId, request));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<ApiMessageResponse> deleteSession(
            @PathVariable Long sessionId) {

        return ResponseEntity.ok(
                conflictDetectionService.deleteSession(sessionId));
    }
}
