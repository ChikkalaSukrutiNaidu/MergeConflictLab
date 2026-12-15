package com.mergeconflictlab.controller;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.RegisterRepositoryRequest;
import com.mergeconflictlab.dto.RepositoryResponse;
import com.mergeconflictlab.service.RepositoryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for registering, listing, inspecting, refreshing, and removing local Git repositories.
 */
@RestController
@RequestMapping("/api/repositories")
public class RepositoryController {

    private final RepositoryService repositoryService;

    public RepositoryController(RepositoryService repositoryService) {
        this.repositoryService = repositoryService;
    }

    @PostMapping
    public ResponseEntity<RepositoryResponse> registerRepository(
            @RequestBody RegisterRepositoryRequest request
    ) {
        RepositoryResponse created = repositoryService.registerRepository(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<RepositoryResponse>> listRepositories() {
        return ResponseEntity.ok(repositoryService.listRepositories());
    }

    @GetMapping("/{id}")
    public ResponseEntity<RepositoryResponse> getRepository(@PathVariable Long id) {
        return ResponseEntity.ok(repositoryService.getRepository(id));
    }

    @PostMapping("/{id}/refresh")
    public ResponseEntity<RepositoryResponse> refreshRepository(@PathVariable Long id) {
        return ResponseEntity.ok(repositoryService.refreshRepository(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiMessageResponse> deleteRepository(@PathVariable Long id) {
        return ResponseEntity.ok(repositoryService.deleteRepository(id));
    }
}
