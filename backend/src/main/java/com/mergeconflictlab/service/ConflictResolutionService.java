
package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ResolveConflictRequest;
import com.mergeconflictlab.entity.ConflictFile;
import com.mergeconflictlab.entity.ConflictSession;
import com.mergeconflictlab.exception.ConflictDetectionException;
import com.mergeconflictlab.repository.ConflictFileRepository;
import com.mergeconflictlab.repository.ConflictSessionRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

@Service
public class ConflictResolutionService {

    private static final int MAX_FILE_SIZE = 1024 * 1024;

    private final ConflictSessionRepository sessionRepository;
    private final ConflictFileRepository fileRepository;
    private final ConflictWorkspaceService workspaceService;
    private final GitCommandRunner commandRunner;

    public ConflictResolutionService(
            ConflictSessionRepository sessionRepository,
            ConflictFileRepository fileRepository,
            ConflictWorkspaceService workspaceService,
            GitCommandRunner commandRunner) {

        this.sessionRepository = sessionRepository;
        this.fileRepository = fileRepository;
        this.workspaceService = workspaceService;
        this.commandRunner = commandRunner;
    }

    public ApiMessageResponse resolveConflict(
            Long sessionId,
            Long fileId,
            ResolveConflictRequest request) {

        if (request == null || request.resolvedContent() == null) {
            throw new ConflictDetectionException(
                    "Resolved content must not be null.");
        }

        byte[] contentBytes =
                request.resolvedContent().getBytes(StandardCharsets.UTF_8);

        if (contentBytes.length > MAX_FILE_SIZE) {
            throw new ConflictDetectionException(
                    "Resolved content exceeds the 1 MB file size limit.");
        }

        ConflictSession session = sessionRepository
                .findWithDetailsById(sessionId)
                .orElseThrow(() -> new ConflictDetectionException(
                        "Conflict session was not found.",
                        HttpStatus.NOT_FOUND));

        ConflictFile conflictFile = fileRepository
                .findByIdAndSessionId(fileId, sessionId)
                .orElseThrow(() -> new ConflictDetectionException(
                        "Conflict file was not found in this session.",
                        HttpStatus.NOT_FOUND));

        if (!"CONTENT".equalsIgnoreCase(conflictFile.getConflictType())) {
            throw new ConflictDetectionException(
                    "Only text content conflicts can be resolved currently.");
        }

        if ("RESOLVED".equalsIgnoreCase(
                conflictFile.getResolutionStatus())) {
            return new ApiMessageResponse(
                    "Conflict file is already resolved.", fileId);
        }

        String workspaceLocation = session.getWorkspaceLocation();

        if (!workspaceService.workspaceExists(workspaceLocation)) {
            throw new ConflictDetectionException(
                    "The isolated conflict workspace is unavailable.",
                    HttpStatus.CONFLICT);
        }

        Path workspace = Path.of(workspaceLocation)
                .toAbsolutePath()
                .normalize();

        if (!workspaceService.isManagedWorkspacePath(workspace)) {
            throw new ConflictDetectionException(
                    "Invalid managed workspace.",
                    HttpStatus.FORBIDDEN);
        }

        Path relativePath;

        try {
            relativePath = Path.of(conflictFile.getRelativePath());

            if (relativePath.isAbsolute()) {
                throw new ConflictDetectionException(
                        "Absolute file paths are not allowed.");
            }

            for (Path part : relativePath) {
                if ("..".equals(part.toString())) {
                    throw new ConflictDetectionException(
                            "Parent directory traversal is not allowed.");
                }
            }

        } catch (InvalidPathException ex) {
            throw new ConflictDetectionException(
                    "The conflicted file path is invalid.");
        }

        Path targetFile = workspace.resolve(relativePath)
                .normalize();

        if (!targetFile.startsWith(workspace)
                || targetFile.equals(workspace)) {
            throw new ConflictDetectionException(
                    "The conflicted file path is outside the workspace.",
                    HttpStatus.FORBIDDEN);
        }

        try {
            validateNoSymbolicLinks(workspace, targetFile);

            if (!Files.isRegularFile(
                    targetFile, LinkOption.NOFOLLOW_LINKS)) {
                throw new ConflictDetectionException(
                        "The conflicted file is missing or is not a regular file.");
            }

            Files.write(
                    targetFile,
                    contentBytes,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    LinkOption.NOFOLLOW_LINKS);

            String gitPath = relativePath.toString().replace('\\', '/');

            GitCommandRunner.GitCommandOutput output =
                    commandRunner.run(
                            workspace,
                            List.of("add", "--", gitPath));

            if (output.exitCode() != 0) {
                throw new ConflictDetectionException(
                        "Git could not stage the resolved file.",
                        HttpStatus.INTERNAL_SERVER_ERROR);
            }

            conflictFile.setResolutionStatus("RESOLVED");
            fileRepository.save(conflictFile);

            return new ApiMessageResponse(
                    "Conflict resolved and file staged successfully.",
                    fileId);

        } catch (IOException ex) {
            throw new ConflictDetectionException(
                    "Unable to save the resolved file.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void validateNoSymbolicLinks(
            Path workspace,
            Path targetFile) {

        Path current = workspace;

        if (Files.isSymbolicLink(current)) {
            throw new ConflictDetectionException(
                    "Symbolic links are not allowed in the workspace.");
        }

        Path relative = workspace.relativize(targetFile);

        for (Path part : relative) {
            current = current.resolve(part);

            if (Files.isSymbolicLink(current)) {
                throw new ConflictDetectionException(
                        "Symbolic links are not allowed in conflicted file paths.",
                        HttpStatus.FORBIDDEN);
            }
        }
    }
}
