package com.mergeconflictlab;

import com.mergeconflictlab.dto.GitInspectionResult;
import com.mergeconflictlab.exception.GitCommandException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.service.GitCommandRunner;
import com.mergeconflictlab.service.GitService;
import com.mergeconflictlab.service.ProcessBuilderGitCommandRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitServiceTest {

    private final GitService gitService = new GitService(new ProcessBuilderGitCommandRunner());

    @TempDir
    Path tempDir;

    @Test
    void shouldInspectValidRepositoryWithBranchesAndChanges() throws Exception {
        Path repoDir = tempDir.resolve("sample-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);

        runGit(repoDir, "branch", "feature/ui");
        Files.writeString(repoDir.resolve("notes.txt"), "uncommitted change\n");

        Path validated = gitService.normalizeAndValidateDirectory(repoDir.toString());
        GitInspectionResult result = gitService.inspectRepository(validated);

        assertEquals(repoDir.toRealPath().toString(), result.normalizedPath());
        assertEquals("MODIFIED", result.status());
        assertTrue(result.localBranches().contains(result.currentBranch()));
        assertTrue(result.localBranches().contains("feature/ui"));
        assertTrue(result.workingTreeChanges().stream().anyMatch(line -> line.contains("notes.txt")));
    }

    @Test
    void shouldHandleRepositoryWithNoCommits() throws Exception {
        Path emptyRepo = tempDir.resolve("empty-repo");
        Files.createDirectories(emptyRepo);
        runGit(emptyRepo, "init");

        Path validated = gitService.normalizeAndValidateDirectory(emptyRepo.toString());
        GitInspectionResult result = gitService.inspectRepository(validated);

        assertEquals("CLEAN", result.status());
        assertTrue(result.localBranches().isEmpty());
        assertTrue(result.currentBranch() != null && !result.currentBranch().isBlank());
    }

    @Test
    void shouldHandleDetachedHeadRepository() throws Exception {
        Path repoDir = tempDir.resolve("detached-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);
        runGit(repoDir, "checkout", "--detach", "HEAD");

        Path validated = gitService.normalizeAndValidateDirectory(repoDir.toString());
        GitInspectionResult result = gitService.inspectRepository(validated);

        assertTrue(result.currentBranch().startsWith("DETACHED ("));
        assertEquals("CLEAN", result.status());
    }

    @Test
    void shouldRejectNonExistentDirectory() {
        Path missing = tempDir.resolve("does-not-exist");

        InvalidRepositoryException ex = assertThrows(
                InvalidRepositoryException.class,
                () -> gitService.normalizeAndValidateDirectory(missing.toString())
        );

        assertTrue(ex.getMessage().contains("does not exist"));
    }

    @Test
    void shouldRejectNonGitDirectory() throws Exception {
        Path plainDir = tempDir.resolve("plain-folder");
        Files.createDirectories(plainDir);

        Path validated = gitService.normalizeAndValidateDirectory(plainDir.toString());

        InvalidRepositoryException ex = assertThrows(
                InvalidRepositoryException.class,
                () -> gitService.inspectRepository(validated)
        );

        assertTrue(ex.getMessage().toLowerCase().contains("not a git repository"));
    }

    @Test
    void shouldRejectSubdirectoryInsideGitRepository() throws Exception {
        Path repoDir = tempDir.resolve("parent-repo");
        Path subDir = repoDir.resolve("src");
        Files.createDirectories(subDir);
        initRepoWithCommit(repoDir);

        Path validatedSubDir = gitService.normalizeAndValidateDirectory(subDir.toString());

        InvalidRepositoryException ex = assertThrows(
                InvalidRepositoryException.class,
                () -> gitService.inspectRepository(validatedSubDir)
        );

        assertTrue(ex.getMessage().contains("root directory"));
    }

    @Test
    void shouldPropagateGitExecutionFailureWhenGitMissingOrTimedOut() throws Exception {
        Path repoDir = tempDir.resolve("mocked-repo");
        Files.createDirectories(repoDir);

        GitCommandRunner missingGitRunner = (path, args) -> {
            throw new GitCommandException(
                    "Git CLI is not installed or is not available on PATH.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        };
        GitService serviceWithMissingGit = new GitService(missingGitRunner);

        GitCommandException ex = assertThrows(
                GitCommandException.class,
                () -> serviceWithMissingGit.inspectRepository(repoDir)
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("Git CLI"));
    }

    @Test
    void shouldHandleUnexpectedNonZeroExitCodeFromGit() throws Exception {
        Path repoDir = tempDir.resolve("failing-git");
        Files.createDirectories(repoDir);

        GitCommandRunner failingRunner = (path, args) ->
                new GitCommandRunner.GitCommandOutput(128, "", "fatal: corrupted index");

        GitService service = new GitService(failingRunner);

        GitCommandException ex = assertThrows(
                GitCommandException.class,
                () -> service.inspectRepository(repoDir)
        );

        assertTrue(ex.getMessage().contains("corrupted index"));
    }

    private void initRepoWithCommit(Path repoDir) throws Exception {
        runGit(repoDir, "init");
        runGit(repoDir, "config", "user.name", "Test User");
        runGit(repoDir, "config", "user.email", "test@example.com");
        Files.writeString(repoDir.resolve("README.md"), "# Test Repo\n");
        runGit(repoDir, "add", "README.md");
        runGit(repoDir, "commit", "-m", "Initial commit");
    }

    private void runGit(Path repoDir, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>();
        command.add("git");
        command.add("-C");
        command.add(repoDir.toString());
        command.addAll(List.of(args));

        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("Test git command failed (" + exit + "): " + output);
        }
    }
}
