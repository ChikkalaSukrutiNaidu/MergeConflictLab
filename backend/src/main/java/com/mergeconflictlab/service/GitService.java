package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.GitInspectionResult;
import com.mergeconflictlab.exception.GitCommandException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.service.GitCommandRunner.GitCommandOutput;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Executes strictly read-only Git operations to validate and inspect local repositories.
 */
@Service
public class GitService {

    private final GitCommandRunner commandRunner;

    public GitService(GitCommandRunner commandRunner) {
        this.commandRunner = commandRunner;
    }

    /**
     * Validates that the supplied path is a non-blank, absolute, existing directory
     * and resolves its canonical filesystem path.
     */
    public Path normalizeAndValidateDirectory(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new InvalidRepositoryException("Repository local path is required.");
        }

        String trimmed = rawPath.trim();
        if (trimmed.indexOf('\0') >= 0) {
            throw new InvalidRepositoryException("Repository path contains invalid characters.");
        }

        Path parsed;
        try {
            parsed = Path.of(trimmed);
        } catch (InvalidPathException ex) {
            throw new InvalidRepositoryException("Invalid repository path format.");
        }

        if (!parsed.isAbsolute()) {
            throw new InvalidRepositoryException("Please provide an absolute local directory path.");
        }

        if (!Files.exists(parsed) || !Files.isDirectory(parsed)) {
            throw new InvalidRepositoryException("Directory does not exist: " + parsed.normalize());
        }

        try {
            return parsed.toRealPath();
        } catch (IOException ex) {
            throw new InvalidRepositoryException("Unable to access directory: " + parsed.normalize());
        }
    }

    /**
     * Inspects a validated directory using read-only Git commands.
     */
    public GitInspectionResult inspectRepository(Path repositoryPath) {
        verifyGitRepositoryRoot(repositoryPath);
        String currentBranch = resolveCurrentBranch(repositoryPath);
        List<String> workingTreeChanges = readWorkingTreeChanges(repositoryPath);
        String status = workingTreeChanges.isEmpty() ? "CLEAN" : "MODIFIED";
        List<String> localBranches = readLocalBranches(repositoryPath);

        return new GitInspectionResult(
                repositoryPath.toString(),
                currentBranch,
                status,
                localBranches,
                workingTreeChanges,
                LocalDateTime.now()
        );
    }

    /**
     * Best-effort read-only inspection for repository details view when a folder may have moved.
     */
    public Optional<GitInspectionResult> inspectIfAccessible(String localPath) {
        try {
            Path path = normalizeAndValidateDirectory(localPath);
            return Optional.of(inspectRepository(path));
        } catch (InvalidRepositoryException | GitCommandException ex) {
            return Optional.empty();
        }
    }

    private void verifyGitRepositoryRoot(Path repositoryPath) {
        GitCommandOutput topLevelOutput = commandRunner.run(
                repositoryPath,
                List.of("rev-parse", "--show-toplevel")
        );

        if (topLevelOutput.exitCode() != 0) {
            String stderrLower = topLevelOutput.stderr() != null
                    ? topLevelOutput.stderr().toLowerCase()
                    : "";
            if (stderrLower.contains("not a git repository")) {
                throw new InvalidRepositoryException("The selected directory is not a Git repository.");
            }
            throw new GitCommandException(
                    "Unable to verify Git repository: " + sanitizeStderr(topLevelOutput.stderr()),
                    HttpStatus.BAD_REQUEST
            );
        }

        String rawTopLevel = topLevelOutput.stdout() != null ? topLevelOutput.stdout().trim() : "";
        if (rawTopLevel.isEmpty()) {
            throw new GitCommandException("Git did not return a repository root path.");
        }

        Path topLevelPath;
        try {
            topLevelPath = Path.of(rawTopLevel).toRealPath();
        } catch (IOException | InvalidPathException ex) {
            topLevelPath = Path.of(rawTopLevel).toAbsolutePath().normalize();
        }

        if (!topLevelPath.equals(repositoryPath)) {
            throw new InvalidRepositoryException(
                    "Please register the Git repository root directory (" + topLevelPath + ") rather than a subdirectory."
            );
        }

        GitCommandOutput workTreeOutput = commandRunner.run(
                repositoryPath,
                List.of("rev-parse", "--is-inside-work-tree")
        );
        if (workTreeOutput.exitCode() != 0 || !"true".equalsIgnoreCase(workTreeOutput.stdout().trim())) {
            throw new InvalidRepositoryException(
                    "Bare Git repositories are not supported; please provide a repository with a working tree."
            );
        }
    }

    private String resolveCurrentBranch(Path repositoryPath) {
        GitCommandOutput branchOutput = commandRunner.run(
                repositoryPath,
                List.of("branch", "--show-current")
        );

        if (branchOutput.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to determine current branch: " + sanitizeStderr(branchOutput.stderr())
            );
        }

        String branchName = branchOutput.stdout() != null ? branchOutput.stdout().trim() : "";
        if (!branchName.isEmpty()) {
            return branchName;
        }

        // Handle detached HEAD or unborn repository without commits
        GitCommandOutput headOutput = commandRunner.run(
                repositoryPath,
                List.of("rev-parse", "--short", "HEAD")
        );
        if (headOutput.exitCode() == 0 && headOutput.stdout() != null && !headOutput.stdout().trim().isEmpty()) {
            return "DETACHED (" + headOutput.stdout().trim() + ")";
        }

        return "NO_COMMITS";
    }

    private List<String> readWorkingTreeChanges(Path repositoryPath) {
        GitCommandOutput statusOutput = commandRunner.run(
                repositoryPath,
                List.of("status", "--short")
        );

        if (statusOutput.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to read Git working-tree status: " + sanitizeStderr(statusOutput.stderr())
            );
        }

        if (statusOutput.stdout() == null || statusOutput.stdout().isBlank()) {
            return List.of();
        }

        return Arrays.stream(statusOutput.stdout().split("\\R"))
                .filter(line -> !line.isBlank())
                .toList();
    }

    private List<String> readLocalBranches(Path repositoryPath) {
        GitCommandOutput branchListOutput = commandRunner.run(
                repositoryPath,
                List.of("branch", "--list")
        );

        if (branchListOutput.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to list local branches: " + sanitizeStderr(branchListOutput.stderr())
            );
        }

        if (branchListOutput.stdout() == null || branchListOutput.stdout().isBlank()) {
            return List.of();
        }

        return Arrays.stream(branchListOutput.stdout().split("\\R"))
                .map(line -> line.replaceFirst("^\\*?\\s+", "").trim())
                .filter(line -> !line.isBlank())
                .toList();
    }

    private String sanitizeStderr(String stderr) {
        if (stderr == null || stderr.isBlank()) {
            return "unknown Git error";
        }
        String firstLine = stderr.split("\\R")[0].trim();
        return firstLine.replaceFirst("(?i)^fatal:\\s*", "");
    }
}
