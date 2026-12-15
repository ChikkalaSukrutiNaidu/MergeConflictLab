
package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.ConflictContentResponse;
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
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

import com.mergeconflictlab.service.GitCommandRunner.GitCommandOutput;

@Service
public class ConflictContentService {

    private static final int MAX_FILE_SIZE = 1024 * 1024;

    private final ConflictSessionRepository sessionRepository;
    private final ConflictFileRepository fileRepository;
    private final ConflictWorkspaceService workspaceService;
    private final GitCommandRunner commandRunner;

    public ConflictContentService(
            ConflictSessionRepository sessionRepository,
            ConflictFileRepository fileRepository,
            ConflictWorkspaceService workspaceService,
            GitCommandRunner commandRunner) {

        this.sessionRepository = sessionRepository;
        this.fileRepository = fileRepository;
        this.workspaceService = workspaceService;
        this.commandRunner = commandRunner;
    }

    public ConflictContentResponse getConflictContent(
            Long sessionId, Long fileId) {

        ConflictSession session = sessionRepository
                .findWithDetailsById(sessionId)
                .orElseThrow(() -> new ConflictDetectionException(
                        "Conflict session not found: " + sessionId,
                        HttpStatus.NOT_FOUND));

        ConflictFile conflictFile = fileRepository
                .findByIdAndSessionId(fileId, sessionId)
                .orElseThrow(() -> new ConflictDetectionException(
                        "Conflict file not found in this session: " + fileId,
                        HttpStatus.NOT_FOUND));

        if (!workspaceService.workspaceExists(
                session.getWorkspaceLocation())) {

            throw new ConflictDetectionException(
                    "The isolated workspace is no longer available.",
                    HttpStatus.GONE);
        }

        Path workspace = Path.of(session.getWorkspaceLocation())
                .toAbsolutePath()
                .normalize();

        String relativePath = conflictFile.getRelativePath();

        validateRelativePath(relativePath);

        String base = readGitStage(workspace, 1, relativePath);
        String target = readGitStage(workspace, 2, relativePath);
        String source = readGitStage(workspace, 3, relativePath);
        String working = readWorkingFile(workspace, relativePath);

        return new ConflictContentResponse(
                sessionId,
                fileId,
                relativePath,
                conflictFile.getConflictType(),
                conflictFile.getResolutionStatus(),
                base,
                target,
                source,
                working
        );
    }

    private String readGitStage(
            Path workspace, int stage, String relativePath) {

        GitCommandOutput output = commandRunner.run(
                workspace,
                List.of("show", ":" + stage + ":" + relativePath)
        );

        if (output.exitCode() != 0) {
            return null;
        }

        String content = output.stdout();

        if (content != null
                && content.getBytes(StandardCharsets.UTF_8).length
                > MAX_FILE_SIZE) {

            throw new ConflictDetectionException(
                    "File exceeds the supported size limit of 1 MB.",
                    HttpStatus.PAYLOAD_TOO_LARGE);
        }

        return content;
    }

    private String readWorkingFile(
            Path workspace, String relativePath) {

        Path filePath = workspace.resolve(relativePath).normalize();

        if (!filePath.startsWith(workspace)) {
            throw new ConflictDetectionException(
                    "Invalid file path.",
                    HttpStatus.BAD_REQUEST);
        }

        if (Files.isSymbolicLink(filePath)) {
            throw new ConflictDetectionException(
                    "Symbolic links cannot be opened as conflict files.",
                    HttpStatus.BAD_REQUEST);
        }

        if (!Files.exists(filePath, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }

        if (!Files.isRegularFile(
                filePath, LinkOption.NOFOLLOW_LINKS)) {

            throw new ConflictDetectionException(
                    "The selected conflict path is not a regular file.",
                    HttpStatus.BAD_REQUEST);
        }

        try {
            if (Files.size(filePath) > MAX_FILE_SIZE) {
                throw new ConflictDetectionException(
                        "File exceeds the supported size limit of 1 MB.",
                        HttpStatus.PAYLOAD_TOO_LARGE);
            }

            byte[] bytes = Files.readAllBytes(filePath);

            // Detect UTF-16 BOM before checking for binary content.
            if (bytes.length >= 2) {

                // UTF-16 Little Endian
                if ((bytes[0] & 0xFF) == 0xFF
                        && (bytes[1] & 0xFF) == 0xFE) {

                    return new String(
                            bytes,
                            2,
                            bytes.length - 2,
                            StandardCharsets.UTF_16LE);
                }

                // UTF-16 Big Endian
                if ((bytes[0] & 0xFF) == 0xFE
                        && (bytes[1] & 0xFF) == 0xFF) {

                    return new String(
                            bytes,
                            2,
                            bytes.length - 2,
                            StandardCharsets.UTF_16BE);
                }
            }

            // Handle ordinary UTF-8 text files.
            for (byte value : bytes) {
                if (value == 0) {
                    throw new ConflictDetectionException(
                            "Binary files are not supported by the text conflict viewer.",
                            HttpStatus.UNPROCESSABLE_ENTITY);
                }
            }

            return new String(bytes, StandardCharsets.UTF_8);

        } catch (IOException ex) {
            throw new ConflictDetectionException(
                    "Unable to read the conflicted working file.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void validateRelativePath(String relativePath) {

        if (relativePath == null
                || relativePath.isBlank()
                || relativePath.indexOf('\0') >= 0) {

            throw new ConflictDetectionException(
                    "Invalid conflict file path.",
                    HttpStatus.BAD_REQUEST);
        }

        Path path = Path.of(relativePath);

        if (path.isAbsolute()) {
            throw new ConflictDetectionException(
                    "Absolute file paths are not allowed.",
                    HttpStatus.BAD_REQUEST);
        }

        for (Path segment : path) {
            if ("..".equals(segment.toString())) {
                throw new ConflictDetectionException(
                        "Path traversal is not allowed.",
                        HttpStatus.BAD_REQUEST);
            }
        }
    }
}
