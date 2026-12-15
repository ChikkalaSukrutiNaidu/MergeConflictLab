package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ConflictFileResponse;
import com.mergeconflictlab.dto.ConflictSessionResponse;
import com.mergeconflictlab.dto.DetectConflictRequest;
import com.mergeconflictlab.entity.ConflictFile;
import com.mergeconflictlab.entity.ConflictSession;
import com.mergeconflictlab.entity.GitRepository;
import com.mergeconflictlab.exception.ConflictDetectionException;
import com.mergeconflictlab.exception.ResourceNotFoundException;
import com.mergeconflictlab.repository.ConflictFileRepository;
import com.mergeconflictlab.repository.ConflictSessionRepository;
import com.mergeconflictlab.repository.GitRepositoryRepository;
import com.mergeconflictlab.service.GitService.DetectedConflictFile;
import com.mergeconflictlab.service.GitService.MergeDetectionOutcome;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;

/**
 * Orchestrates isolated Git merge conflict detection sessions and persists results in MySQL.
 */
@Service
public class ConflictDetectionService {

    private final GitRepositoryRepository repositoryStore;
    private final ConflictSessionRepository sessionRepository;
    private final ConflictFileRepository conflictFileRepository;
    private final GitService gitService;
    private final ConflictWorkspaceService workspaceService;

    public ConflictDetectionService(
            GitRepositoryRepository repositoryStore,
            ConflictSessionRepository sessionRepository,
            ConflictFileRepository conflictFileRepository,
            GitService gitService,
            ConflictWorkspaceService workspaceService
    ) {
        this.repositoryStore = repositoryStore;
        this.sessionRepository = sessionRepository;
        this.conflictFileRepository = conflictFileRepository;
        this.gitService = gitService;
        this.workspaceService = workspaceService;
    }

    @Transactional
    public ConflictSessionResponse detectConflicts(DetectConflictRequest request) {
        if (request == null || request.repositoryId() == null) {
            throw new ConflictDetectionException("Repository selection is required.");
        }

        GitRepository repository = repositoryStore.findById(request.repositoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Repository not found with id: " + request.repositoryId()
                ));

        Path originalRepoPath = gitService.normalizeAndValidateDirectory(repository.getLocalPath());
        String targetBranch = gitService.validateBranchName(
                originalRepoPath, request.targetBranch(), "Target branch"
        );
        String sourceBranch = gitService.validateBranchName(
                originalRepoPath, request.sourceBranch(), "Source branch"
        );

        if (targetBranch.equals(sourceBranch)) {
            throw new ConflictDetectionException("Target branch and source branch must be different.");
        }

        // Read-only preflight checks on the original repository before creating a workspace
        gitService.verifyRepositoryReadyForMerge(originalRepoPath, targetBranch, sourceBranch);

        Path workspaceDir = workspaceService.allocateWorkspacePath();
        try {
            gitService.cloneToIsolatedWorkspace(originalRepoPath, workspaceDir);
            MergeDetectionOutcome outcome = gitService.detectMergeConflictsInWorkspace(
                    workspaceDir,
                    targetBranch,
                    sourceBranch
            );

            ConflictSession session = new ConflictSession();
            session.setRepository(repository);
            session.setTargetBranch(targetBranch);
            session.setSourceBranch(sourceBranch);
            session.setSessionStatus(outcome.sessionStatus());
            session.setDetectionResult(outcome.detectionResult());
            session.setWorkspaceLocation(workspaceDir.toString());

            for (DetectedConflictFile detected : outcome.files()) {
                ConflictFile file = new ConflictFile();
                file.setRelativePath(detected.relativePath());
                file.setConflictType(detected.conflictType());
                file.setResolutionStatus("UNRESOLVED");
                session.addFile(file);
            }

            ConflictSession saved = sessionRepository.save(session);
            return toSessionResponse(saved);
        } catch (RuntimeException ex) {
            // Clean up the temporary workspace automatically when detection fails
            cleanupWorkspaceBestEffort(workspaceDir);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<ConflictSessionResponse> listSessions(Long repositoryId) {
        List<ConflictSession> sessions = repositoryId != null
                ? sessionRepository.findByRepositoryIdOrderByCreatedAtDesc(repositoryId)
                : sessionRepository.findAllByOrderByCreatedAtDesc();

        return sessions.stream()
                .map(this::toSessionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConflictSessionResponse getSession(Long sessionId) {
        ConflictSession session = sessionRepository.findWithDetailsById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conflict session not found with id: " + sessionId
                ));
        return toSessionResponse(session);
    }

    @Transactional(readOnly = true)
    public List<ConflictFileResponse> getSessionFiles(Long sessionId) {
        if (!sessionRepository.existsById(sessionId)) {
            throw new ResourceNotFoundException("Conflict session not found with id: " + sessionId);
        }
        return conflictFileRepository.findBySessionIdOrderByIdAsc(sessionId).stream()
                .map(this::toFileResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConflictFileResponse getSessionFile(Long sessionId, Long fileId) {
        if (!sessionRepository.existsById(sessionId)) {
            throw new ResourceNotFoundException("Conflict session not found with id: " + sessionId);
        }
        ConflictFile file = conflictFileRepository.findByIdAndSessionId(fileId, sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conflict file not found with id: " + fileId + " in session: " + sessionId
                ));
        return toFileResponse(file);
    }

    @Transactional
    public ApiMessageResponse deleteSession(Long sessionId) {
        ConflictSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conflict session not found with id: " + sessionId
                ));
        String workspaceLocation = session.getWorkspaceLocation();
        sessionRepository.delete(session);
        sessionRepository.flush();
        workspaceService.deleteWorkspaceSafely(workspaceLocation);

        return new ApiMessageResponse(
                "Conflict session and its isolated workspace were deleted. Original repository was untouched.",
                sessionId
        );
    }

    private void cleanupWorkspaceBestEffort(Path workspaceDir) {
        try {
            workspaceService.deleteWorkspaceSafely(workspaceDir);
        } catch (RuntimeException ignored) {
            // Preserve the primary detection error if cleanup encounters a transient filesystem lock
        }
    }

    private ConflictSessionResponse toSessionResponse(ConflictSession session) {
        List<ConflictFileResponse> fileResponses = session.getFiles().stream()
                .map(this::toFileResponse)
                .toList();

        return new ConflictSessionResponse(
                session.getId(),
                session.getRepository().getId(),
                session.getRepository().getName(),
                session.getTargetBranch(),
                session.getSourceBranch(),
                session.getSessionStatus(),
                session.getDetectionResult(),
                fileResponses.size(),
                workspaceService.workspaceExists(session.getWorkspaceLocation()),
                session.getCreatedAt(),
                fileResponses
        );
    }

    private ConflictFileResponse toFileResponse(ConflictFile file) {
        return new ConflictFileResponse(
                file.getId(),
                file.getSession().getId(),
                file.getRelativePath(),
                file.getConflictType(),
                file.getResolutionStatus()
        );
    }
}
