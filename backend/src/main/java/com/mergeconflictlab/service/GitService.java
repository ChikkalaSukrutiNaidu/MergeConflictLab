package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.GitInspectionResult;
import com.mergeconflictlab.exception.ConflictDetectionException;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Executes Git CLI operations safely via ProcessBuilder.
 * Phase 2 methods inspect original repositories strictly read-only.
 * Phase 3 methods run experimental merges exclusively inside isolated temporary workspace copies.
 */
@Service
public class GitService {

    private static final Pattern CONFLICT_LINE_PATTERN = Pattern.compile(
            "^CONFLICT \\(([^)]+)\\):\\s*(.+)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> UNMERGED_STATUS_CODES = Set.of(
            "DD", "AU", "UD", "UA", "DU", "AA", "UU"
    );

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

    /**
     * Validates a branch name using Git's ref-format rules and rejects option-like or traversal inputs.
     */
    public String validateBranchName(Path repositoryPath, String rawBranch, String fieldLabel) {
        if (rawBranch == null || rawBranch.isBlank()) {
            throw new ConflictDetectionException(fieldLabel + " is required.");
        }

        String branch = rawBranch.trim();
        if (branch.startsWith("-")
                || branch.contains("..")
                || branch.contains("\\")
                || branch.indexOf('\0') >= 0
                || branch.chars().anyMatch(Character::isWhitespace)) {
            throw new ConflictDetectionException("Invalid " + fieldLabel.toLowerCase() + " name: " + branch);
        }

        GitCommandOutput checkOutput = commandRunner.run(
                repositoryPath,
                List.of("check-ref-format", "--branch", branch)
        );
        if (checkOutput.exitCode() != 0) {
            throw new ConflictDetectionException("Invalid " + fieldLabel.toLowerCase() + " name: " + branch);
        }

        return branch;
    }

    /**
     * Verifies (read-only) that the original repository is valid, has at least one commit,
     * and contains both requested local branches.
     */
    public void verifyRepositoryReadyForMerge(Path originalRepoPath, String targetBranch, String sourceBranch) {
        verifyGitRepositoryRoot(originalRepoPath);

        GitCommandOutput headOutput = commandRunner.run(
                originalRepoPath,
                List.of("rev-parse", "--verify", "HEAD")
        );
        if (headOutput.exitCode() != 0) {
            throw new ConflictDetectionException(
                    "Repository has no commits yet (empty or unborn repository). Create at least one commit before detecting merge conflicts."
            );
        }

        ensureLocalBranchExists(originalRepoPath, targetBranch);
        ensureLocalBranchExists(originalRepoPath, sourceBranch);
    }

    /**
     * Clones the registered repository into an isolated temporary workspace without hardlinks.
     * The original repository is never modified.
     */
    public void cloneToIsolatedWorkspace(Path originalRepoPath, Path workspaceDir) {
        GitCommandOutput cloneOutput = commandRunner.runRaw(
                List.of("clone", "--no-hardlinks", "--", originalRepoPath.toString(), workspaceDir.toString())
        );

        if (cloneOutput.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to create isolated temporary workspace: " + sanitizeStderr(cloneOutput.stderr())
            );
        }
    }

    /**
     * Verifies both branches exist in the isolated clone, checks out targetBranch,
     * performs a non-committing merge of sourceBranch, and classifies any conflicts.
     */
    public MergeDetectionOutcome detectMergeConflictsInWorkspace(
            Path workspaceDir,
            String targetBranch,
            String sourceBranch
    ) {
        String targetRemoteRef = "refs/remotes/origin/" + targetBranch;
        String sourceRemoteRef = "refs/remotes/origin/" + sourceBranch;

        ensureRefExistsInWorkspace(workspaceDir, targetRemoteRef, targetBranch);
        ensureRefExistsInWorkspace(workspaceDir, sourceRemoteRef, sourceBranch);

        GitCommandOutput checkoutTarget = commandRunner.run(
                workspaceDir,
                List.of("checkout", "-B", targetBranch, targetRemoteRef)
        );
        if (checkoutTarget.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to check out target branch '" + targetBranch + "' in isolated workspace: "
                            + sanitizeStderr(checkoutTarget.stderr())
            );
        }

        // Ensure local branch reference for sourceBranch also exists in the isolated clone
        GitCommandOutput createSourceBranch = commandRunner.run(
                workspaceDir,
                List.of("branch", "-f", sourceBranch, sourceRemoteRef)
        );
        if (createSourceBranch.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to prepare source branch '" + sourceBranch + "' in isolated workspace: "
                            + sanitizeStderr(createSourceBranch.stderr())
            );
        }

        ensureLocalBranchExists(workspaceDir, targetBranch);
        ensureLocalBranchExists(workspaceDir, sourceBranch);

        GitCommandOutput mergeOutput = commandRunner.run(
                workspaceDir,
                List.of(
                        "-c", "user.name=MergeConflictLab",
                        "-c", "user.email=noreply@mergeconflictlab.local",
                        "merge", "--no-commit", "--no-ff", sourceBranch
                )
        );

        if (mergeOutput.exitCode() == 0) {
            return new MergeDetectionOutcome(
                    "NO_CONFLICTS",
                    "Merge simulation succeeded cleanly with no conflicts between '"
                            + sourceBranch + "' and '" + targetBranch + "'.",
                    List.of()
            );
        }

        String combinedMergeOutput = combineOutput(mergeOutput.stdout(), mergeOutput.stderr());
        List<DetectedConflictFile> conflicts = collectAndClassifyConflicts(workspaceDir, combinedMergeOutput);

        if (!conflicts.isEmpty()) {
            return new MergeDetectionOutcome(
                    "CONFLICTS_DETECTED",
                    "Detected " + conflicts.size() + " conflicted file(s) when merging '"
                            + sourceBranch + "' into '" + targetBranch + "'.",
                    conflicts
            );
        }

        if (combinedMergeOutput.toLowerCase().contains("refusing to merge unrelated histories")) {
            throw new ConflictDetectionException(
                    "Branches '" + sourceBranch + "' and '" + targetBranch
                            + "' have unrelated commit histories and cannot be merged automatically.",
                    HttpStatus.UNPROCESSABLE_ENTITY
            );
        }

        throw new GitCommandException(
                "Git merge failed inside isolated workspace: " + sanitizeStderr(combinedMergeOutput)
        );
    }

    /**
     * Collects unmerged entries using both `git ls-files --unmerged -z` and `git status --porcelain=v1 -z`,
     * combined with Git's `CONFLICT (...)` messages for rename and special conflict classification.
     */
    List<DetectedConflictFile> collectAndClassifyConflicts(Path workspaceDir, String mergeOutput) {
        Map<String, Set<Integer>> stagesByPath = readUnmergedIndexStages(workspaceDir);
        Map<String, String> statusCodeByPath = readUnmergedStatusCodes(workspaceDir);
        List<ConflictHint> conflictHints = parseConflictHints(mergeOutput);

        Set<String> allConflictPaths = new LinkedHashSet<>();
        allConflictPaths.addAll(stagesByPath.keySet());
        allConflictPaths.addAll(statusCodeByPath.keySet());

        List<DetectedConflictFile> results = new ArrayList<>();
        for (String rawPath : allConflictPaths) {
            String safeRelativePath = validateRelativeConflictPath(rawPath);
            Set<Integer> stages = stagesByPath.getOrDefault(rawPath, Set.of());
            String statusCode = statusCodeByPath.getOrDefault(rawPath, "");
            String conflictType = classifyConflict(safeRelativePath, statusCode, stages, conflictHints);
            results.add(new DetectedConflictFile(safeRelativePath, conflictType));
        }

        return results;
    }

    private void ensureLocalBranchExists(Path repoPath, String branchName) {
        GitCommandOutput refOutput = commandRunner.run(
                repoPath,
                List.of("show-ref", "--verify", "--quiet", "refs/heads/" + branchName)
        );
        if (refOutput.exitCode() != 0) {
            throw new ConflictDetectionException(
                    "Branch '" + branchName + "' does not exist in the repository."
            );
        }
    }

    private void ensureRefExistsInWorkspace(Path workspaceDir, String fullRef, String displayBranch) {
        GitCommandOutput refOutput = commandRunner.run(
                workspaceDir,
                List.of("show-ref", "--verify", "--quiet", fullRef)
        );
        if (refOutput.exitCode() != 0) {
            throw new ConflictDetectionException(
                    "Branch '" + displayBranch + "' was not found in the isolated repository clone."
            );
        }
    }

    private Map<String, Set<Integer>> readUnmergedIndexStages(Path workspaceDir) {
        GitCommandOutput output = commandRunner.run(
                workspaceDir,
                List.of("ls-files", "--unmerged", "-z")
        );
        if (output.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to inspect unmerged Git index stages: " + sanitizeStderr(output.stderr())
            );
        }

        Map<String, Set<Integer>> stagesByPath = new LinkedHashMap<>();
        String stdout = output.stdout();
        if (stdout == null || stdout.isEmpty()) {
            return stagesByPath;
        }

        String[] entries = stdout.split("\0");
        for (String entry : entries) {
            if (entry.isEmpty()) {
                continue;
            }
            int tabIndex = entry.indexOf('\t');
            if (tabIndex <= 0 || tabIndex >= entry.length() - 1) {
                continue;
            }
            String metadata = entry.substring(0, tabIndex).trim();
            String path = entry.substring(tabIndex + 1);
            String[] metaParts = metadata.split("\\s+");
            if (metaParts.length >= 3) {
                try {
                    int stage = Integer.parseInt(metaParts[2]);
                    stagesByPath.computeIfAbsent(path, ignored -> new LinkedHashSet<>()).add(stage);
                } catch (NumberFormatException ignored) {
                    // Ignore malformed stage token
                }
            }
        }

        return stagesByPath;
    }

    private Map<String, String> readUnmergedStatusCodes(Path workspaceDir) {
        GitCommandOutput output = commandRunner.run(
                workspaceDir,
                List.of("status", "--porcelain=v1", "-z")
        );
        if (output.exitCode() != 0) {
            throw new GitCommandException(
                    "Failed to inspect Git merge status: " + sanitizeStderr(output.stderr())
            );
        }

        Map<String, String> statusByPath = new LinkedHashMap<>();
        String stdout = output.stdout();
        if (stdout == null || stdout.isEmpty()) {
            return statusByPath;
        }

        String[] tokens = stdout.split("\0", -1);
        int i = 0;
        while (i < tokens.length) {
            String token = tokens[i];
            i++;
            if (token.length() < 4) {
                continue;
            }
            String xy = token.substring(0, 2);
            String filePath = token.substring(3);

            char x = xy.charAt(0);
            char y = xy.charAt(1);
            if (x == 'R' || x == 'C' || y == 'R' || y == 'C') {
                // Skip secondary original-path token emitted for rename/copy entries in -z mode
                if (i < tokens.length) {
                    i++;
                }
            }

            if (UNMERGED_STATUS_CODES.contains(xy)) {
                statusByPath.put(filePath, xy);
            }
        }

        return statusByPath;
    }

    private List<ConflictHint> parseConflictHints(String mergeOutput) {
        if (mergeOutput == null || mergeOutput.isBlank()) {
            return List.of();
        }
        List<ConflictHint> hints = new ArrayList<>();
        for (String line : mergeOutput.split("\\R")) {
            Matcher matcher = CONFLICT_LINE_PATTERN.matcher(line.trim());
            if (matcher.matches()) {
                hints.add(new ConflictHint(matcher.group(1).trim().toLowerCase(), matcher.group(2).trim()));
            }
        }
        return hints;
    }

    private String classifyConflict(
            String path,
            String statusCode,
            Set<Integer> stages,
            List<ConflictHint> hints
    ) {
        for (ConflictHint hint : hints) {
            if (hint.detail().contains(path)) {
                String reason = hint.reason();
                if (reason.startsWith("rename/rename")) {
                    return "RENAME_RENAME";
                }
                if (reason.startsWith("rename/delete")) {
                    return "RENAME_DELETE";
                }
                if (reason.startsWith("rename/")) {
                    return "RENAME_CONFLICT";
                }
                if (reason.contains("file/directory") || reason.contains("directory/file")) {
                    return "FILE_DIRECTORY";
                }
            }
        }

        return switch (statusCode) {
            case "UU" -> "CONTENT";
            case "AA" -> "ADD_ADD";
            case "UD" -> "MODIFY_DELETE";
            case "DU" -> "DELETE_MODIFY";
            case "DD" -> "BOTH_DELETED";
            case "AU" -> hasAnyRenameHint(hints) ? "RENAME_CONFLICT" : "ADD_MODIFY";
            case "UA" -> hasAnyRenameHint(hints) ? "RENAME_CONFLICT" : "MODIFY_ADD";
            default -> classifyFromIndexStages(stages, hints);
        };
    }

    private String classifyFromIndexStages(Set<Integer> stages, List<ConflictHint> hints) {
        if (stages.contains(1) && stages.contains(2) && stages.contains(3)) {
            return "CONTENT";
        }
        if (!stages.contains(1) && stages.contains(2) && stages.contains(3)) {
            return "ADD_ADD";
        }
        if (stages.contains(1) && stages.contains(2) && !stages.contains(3)) {
            return "MODIFY_DELETE";
        }
        if (stages.contains(1) && !stages.contains(2) && stages.contains(3)) {
            return "DELETE_MODIFY";
        }
        if (hasAnyRenameHint(hints)) {
            return "RENAME_CONFLICT";
        }
        return "SPECIAL_CONFLICT";
    }

    private boolean hasAnyRenameHint(List<ConflictHint> hints) {
        return hints.stream().anyMatch(hint -> hint.reason().startsWith("rename/"));
    }

    private String validateRelativeConflictPath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new GitCommandException("Git reported an empty conflicted file path.");
        }
        String normalized = rawPath.replace('\\', '/').trim();
        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw new GitCommandException("Unsafe absolute path returned by Git conflict output.");
        }
        for (String segment : normalized.split("/")) {
            if ("..".equals(segment)) {
                throw new GitCommandException("Unsafe path traversal segment returned by Git conflict output.");
            }
        }
        return normalized;
    }

    private String combineOutput(String stdout, String stderr) {
        String out = stdout != null ? stdout.trim() : "";
        String err = stderr != null ? stderr.trim() : "";
        if (out.isEmpty()) return err;
        if (err.isEmpty()) return out;
        return out + "\n" + err;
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

    private record ConflictHint(String reason, String detail) {
    }

    public record DetectedConflictFile(String relativePath, String conflictType) {
    }

    public record MergeDetectionOutcome(
            String sessionStatus,
            String detectionResult,
            List<DetectedConflictFile> files
    ) {
    }
}
