package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.GitInspectionResult;
import com.mergeconflictlab.dto.RegisterRepositoryRequest;
import com.mergeconflictlab.dto.RepositoryResponse;
import com.mergeconflictlab.entity.ConflictSession;
import com.mergeconflictlab.entity.GitRepository;
import com.mergeconflictlab.exception.DuplicateRepositoryException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.exception.ResourceNotFoundException;
import com.mergeconflictlab.repository.ConflictSessionRepository;
import com.mergeconflictlab.repository.GitRepositoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Manages registration, listing, inspection, refreshing, and removal of local Git repositories.
 */
@Service
public class RepositoryService {

    private static final int MAX_NAME_LENGTH = 150;

    private final GitRepositoryRepository repositoryStore;
    private final ConflictSessionRepository conflictSessionRepository;
    private final GitService gitService;
    private final ConflictWorkspaceService workspaceService;

    public RepositoryService(
            GitRepositoryRepository repositoryStore,
            ConflictSessionRepository conflictSessionRepository,
            GitService gitService,
            ConflictWorkspaceService workspaceService
    ) {
        this.repositoryStore = repositoryStore;
        this.conflictSessionRepository = conflictSessionRepository;
        this.gitService = gitService;
        this.workspaceService = workspaceService;
    }

    @Transactional
    public RepositoryResponse registerRepository(RegisterRepositoryRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new InvalidRepositoryException("Repository name is required.");
        }

        String trimmedName = request.name().trim();
        if (trimmedName.length() > MAX_NAME_LENGTH) {
            throw new InvalidRepositoryException(
                    "Repository name must not exceed " + MAX_NAME_LENGTH + " characters."
            );
        }

        Path normalizedPath = gitService.normalizeAndValidateDirectory(request.localPath());
        String canonicalPath = normalizedPath.toString();

        if (repositoryStore.existsByLocalPathIgnoreCase(canonicalPath)) {
            throw new DuplicateRepositoryException(
                    "Repository is already registered for path: " + canonicalPath
            );
        }

        GitInspectionResult inspection = gitService.inspectRepository(normalizedPath);

        GitRepository entity = new GitRepository();
        entity.setName(trimmedName);
        entity.setLocalPath(canonicalPath);
        entity.setCurrentBranch(inspection.currentBranch());
        entity.setStatus(inspection.status());
        entity.setCreatedAt(inspection.checkedAt());
        entity.setLastCheckedAt(inspection.checkedAt());

        GitRepository saved = repositoryStore.save(entity);
        return toResponse(saved, inspection.localBranches(), inspection.workingTreeChanges());
    }

    @Transactional(readOnly = true)
    public List<RepositoryResponse> listRepositories() {
        return repositoryStore.findAllByOrderByCreatedAtDesc().stream()
                .map(repo -> toResponse(repo, List.of(), List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RepositoryResponse getRepository(Long id) {
        GitRepository entity = findRepositoryOrThrow(id);
        Optional<GitInspectionResult> liveInspection = gitService.inspectIfAccessible(entity.getLocalPath());

        if (liveInspection.isPresent()) {
            GitInspectionResult inspection = liveInspection.get();
            return new RepositoryResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getLocalPath(),
                    inspection.currentBranch(),
                    inspection.status(),
                    inspection.localBranches(),
                    inspection.workingTreeChanges(),
                    entity.getCreatedAt(),
                    entity.getLastCheckedAt()
            );
        }

        return new RepositoryResponse(
                entity.getId(),
                entity.getName(),
                entity.getLocalPath(),
                entity.getCurrentBranch(),
                "UNAVAILABLE",
                List.of(),
                List.of(),
                entity.getCreatedAt(),
                entity.getLastCheckedAt()
        );
    }

    @Transactional
    public RepositoryResponse refreshRepository(Long id) {
        GitRepository entity = findRepositoryOrThrow(id);
        Path normalizedPath = gitService.normalizeAndValidateDirectory(entity.getLocalPath());
        GitInspectionResult inspection = gitService.inspectRepository(normalizedPath);

        entity.setCurrentBranch(inspection.currentBranch());
        entity.setStatus(inspection.status());
        entity.setLastCheckedAt(inspection.checkedAt());

        GitRepository updated = repositoryStore.save(entity);
        return toResponse(updated, inspection.localBranches(), inspection.workingTreeChanges());
    }

    @Transactional
    public ApiMessageResponse deleteRepository(Long id) {
        GitRepository entity = findRepositoryOrThrow(id);

        // Clean up associated conflict sessions and managed temporary workspaces without touching original files
        List<ConflictSession> associatedSessions = conflictSessionRepository.findByRepositoryId(id);
        List<String> workspaceLocations = associatedSessions.stream()
                .map(ConflictSession::getWorkspaceLocation)
                .toList();

        if (!associatedSessions.isEmpty()) {
            conflictSessionRepository.deleteAll(associatedSessions);
            conflictSessionRepository.flush();
        }

        repositoryStore.delete(entity);
        repositoryStore.flush();

        for (String location : workspaceLocations) {
            workspaceService.deleteWorkspaceSafely(location);
        }

        return new ApiMessageResponse(
                "Repository registration and associated detection sessions removed. Local files on disk were not modified.",
                id
        );
    }

    private GitRepository findRepositoryOrThrow(Long id) {
        return repositoryStore.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found with id: " + id));
    }

    private RepositoryResponse toResponse(
            GitRepository entity,
            List<String> localBranches,
            List<String> workingTreeChanges
    ) {
        return new RepositoryResponse(
                entity.getId(),
                entity.getName(),
                entity.getLocalPath(),
                entity.getCurrentBranch(),
                entity.getStatus(),
                localBranches,
                workingTreeChanges,
                entity.getCreatedAt(),
                entity.getLastCheckedAt()
        );
    }
}
