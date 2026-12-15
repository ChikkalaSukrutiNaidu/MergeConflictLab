package com.mergeconflictlab;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.ConflictFileResponse;
import com.mergeconflictlab.dto.ConflictSessionResponse;
import com.mergeconflictlab.dto.DetectConflictRequest;
import com.mergeconflictlab.entity.ConflictFile;
import com.mergeconflictlab.entity.ConflictSession;
import com.mergeconflictlab.entity.GitRepository;
import com.mergeconflictlab.exception.ConflictDetectionException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.repository.ConflictFileRepository;
import com.mergeconflictlab.repository.ConflictSessionRepository;
import com.mergeconflictlab.repository.GitRepositoryRepository;
import com.mergeconflictlab.service.ConflictDetectionService;
import com.mergeconflictlab.service.ConflictWorkspaceService;
import com.mergeconflictlab.service.GitService;
import com.mergeconflictlab.service.ProcessBuilderGitCommandRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class ConflictDetectionServiceTest {

    @Mock
    private GitRepositoryRepository repositoryStore;

    @Mock
    private ConflictSessionRepository sessionRepository;

    @Mock
    private ConflictFileRepository conflictFileRepository;

    private ConflictWorkspaceService workspaceService;
    private ConflictDetectionService detectionService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        GitService gitService = new GitService(new ProcessBuilderGitCommandRunner());
        workspaceService = new ConflictWorkspaceService(tempDir.resolve("managed-workspaces").toString());
        detectionService = new ConflictDetectionService(
                repositoryStore,
                sessionRepository,
                conflictFileRepository,
                gitService,
                workspaceService
        );
    }

    @Test
    void shouldDetectNoConflictsAndKeepSessionAndWorkspaceWithoutTouchingOriginalRepo() throws Exception {
        Path repoDir = createRepoWithBaseCommit("clean-merge-repo");
        String defaultBranch = currentBranch(repoDir);

        runGit(repoDir, "checkout", "-b", "feature/docs");
        Files.writeString(repoDir.resolve("docs.md"), "Docs added on feature branch\n");
        runGit(repoDir, "add", "docs.md");
        runGit(repoDir, "commit", "-m", "Add docs");

        runGit(repoDir, "checkout", defaultBranch);
        String originalHead = headCommit(repoDir);
        Files.writeString(repoDir.resolve("untracked-note.txt"), "keep untouched");

        GitRepository entity = registeredRepo(1L, "Clean Repo", repoDir);
        given(repositoryStore.findById(1L)).willReturn(Optional.of(entity));
        AtomicReference<ConflictSession> savedSessionRef = stubSessionSave(100L);

        ConflictSessionResponse response = detectionService.detectConflicts(
                new DetectConflictRequest(1L, defaultBranch, "feature/docs")
        );

        assertEquals("NO_CONFLICTS", response.sessionStatus());
        assertEquals(0, response.conflictCount());
        assertTrue(response.workspaceActive());
        assertNotNull(savedSessionRef.get().getWorkspaceLocation());
        assertTrue(workspaceService.workspaceExists(savedSessionRef.get().getWorkspaceLocation()));

        // Verify original repository remained completely untouched
        assertEquals(defaultBranch, currentBranch(repoDir));
        assertEquals(originalHead, headCommit(repoDir));
        assertTrue(runGit(repoDir, "status", "--short").contains("untracked-note.txt"));
    }

    @Test
    void shouldDetectContentConflictAndKeepOriginalRepoUntouched() throws Exception {
        Path repoDir = createRepoWithBaseCommit("content-conflict-repo");
        String defaultBranch = currentBranch(repoDir);

        runGit(repoDir, "checkout", "-b", "feature/price-change");
        Files.writeString(repoDir.resolve("app.txt"), "price=200\n");
        runGit(repoDir, "add", "app.txt");
        runGit(repoDir, "commit", "-m", "Update price on feature");

        runGit(repoDir, "checkout", defaultBranch);
        Files.writeString(repoDir.resolve("app.txt"), "price=150\n");
        runGit(repoDir, "add", "app.txt");
        runGit(repoDir, "commit", "-m", "Update price on target");

        String originalHead = headCommit(repoDir);
        GitRepository entity = registeredRepo(2L, "Content Repo", repoDir);
        given(repositoryStore.findById(2L)).willReturn(Optional.of(entity));
        AtomicReference<ConflictSession> savedSessionRef = stubSessionSave(101L);

        ConflictSessionResponse response = detectionService.detectConflicts(
                new DetectConflictRequest(2L, defaultBranch, "feature/price-change")
        );

        assertEquals("CONFLICTS_DETECTED", response.sessionStatus());
        assertEquals(1, response.conflictCount());
        assertTrue(response.workspaceActive());
        ConflictFileResponse file = response.files().get(0);
        assertEquals("app.txt", file.relativePath());
        assertEquals("CONTENT", file.conflictType());
        assertEquals("UNRESOLVED", file.resolutionStatus());

        // Original repo must still be clean on defaultBranch at originalHead
        assertEquals(defaultBranch, currentBranch(repoDir));
        assertEquals(originalHead, headCommit(repoDir));
        assertEquals("", runGit(repoDir, "status", "--short").trim());

        // Deleting the session cleans up the managed workspace without touching original repo
        given(sessionRepository.findById(101L)).willReturn(Optional.of(savedSessionRef.get()));
        ApiMessageResponse deleted = detectionService.deleteSession(101L);
        assertEquals(101L, deleted.id());
        assertFalse(workspaceService.workspaceExists(savedSessionRef.get().getWorkspaceLocation()));
        assertTrue(Files.exists(repoDir.resolve("app.txt")));
    }

    @Test
    void shouldDetectAddAddAndModifyDeleteConflicts() throws Exception {
        Path repoDir = createRepoWithBaseCommit("multi-conflict-repo");
        String defaultBranch = currentBranch(repoDir);

        runGit(repoDir, "checkout", "-b", "feature/refactor");
        Files.writeString(repoDir.resolve("shared.txt"), "from feature\n");
        runGit(repoDir, "rm", "app.txt");
        runGit(repoDir, "add", "shared.txt");
        runGit(repoDir, "commit", "-m", "Add shared and delete app on feature");

        runGit(repoDir, "checkout", defaultBranch);
        Files.writeString(repoDir.resolve("shared.txt"), "from target\n");
        Files.writeString(repoDir.resolve("app.txt"), "modified on target\n");
        runGit(repoDir, "add", "shared.txt", "app.txt");
        runGit(repoDir, "commit", "-m", "Add shared and modify app on target");

        GitRepository entity = registeredRepo(3L, "Multi Conflict Repo", repoDir);
        given(repositoryStore.findById(3L)).willReturn(Optional.of(entity));
        stubSessionSave(102L);

        ConflictSessionResponse response = detectionService.detectConflicts(
                new DetectConflictRequest(3L, defaultBranch, "feature/refactor")
        );

        assertEquals("CONFLICTS_DETECTED", response.sessionStatus());
        assertEquals(2, response.conflictCount());
        assertTrue(response.files().stream().anyMatch(
                f -> "shared.txt".equals(f.relativePath()) && "ADD_ADD".equals(f.conflictType())
        ));
        assertTrue(response.files().stream().anyMatch(
                f -> "app.txt".equals(f.relativePath()) && "MODIFY_DELETE".equals(f.conflictType())
        ));
    }

    @Test
    void shouldDetectRenameConflict() throws Exception {
        Path repoDir = createRepoWithBaseCommit("rename-conflict-repo");
        String defaultBranch = currentBranch(repoDir);

        runGit(repoDir, "checkout", "-b", "feature/rename");
        runGit(repoDir, "mv", "app.txt", "config.txt");
        runGit(repoDir, "commit", "-m", "Rename app to config");

        runGit(repoDir, "checkout", defaultBranch);
        runGit(repoDir, "rm", "app.txt");
        runGit(repoDir, "commit", "-m", "Delete app on target");

        GitRepository entity = registeredRepo(4L, "Rename Repo", repoDir);
        given(repositoryStore.findById(4L)).willReturn(Optional.of(entity));
        stubSessionSave(103L);

        ConflictSessionResponse response = detectionService.detectConflicts(
                new DetectConflictRequest(4L, defaultBranch, "feature/rename")
        );

        assertEquals("CONFLICTS_DETECTED", response.sessionStatus());
        assertTrue(response.files().stream().anyMatch(
                f -> "config.txt".equals(f.relativePath()) && f.conflictType().startsWith("RENAME")
        ));
    }

    @Test
    void shouldRejectUnrelatedHistoriesAndCleanUpWorkspaceAutomatically() throws Exception {
        Path repoDir = createRepoWithBaseCommit("unrelated-repo");
        String defaultBranch = currentBranch(repoDir);

        runGit(repoDir, "checkout", "--orphan", "orphan-branch");
        runGit(repoDir, "rm", "-rf", ".");
        Files.writeString(repoDir.resolve("orphan.txt"), "orphan root\n");
        runGit(repoDir, "add", "orphan.txt");
        runGit(repoDir, "commit", "-m", "Orphan commit");
        runGit(repoDir, "checkout", defaultBranch);

        GitRepository entity = registeredRepo(5L, "Unrelated Repo", repoDir);
        given(repositoryStore.findById(5L)).willReturn(Optional.of(entity));

        ConflictDetectionException ex = assertThrows(
                ConflictDetectionException.class,
                () -> detectionService.detectConflicts(
                        new DetectConflictRequest(5L, defaultBranch, "orphan-branch")
                )
        );

        assertTrue(ex.getMessage().toLowerCase().contains("unrelated"));
        // Verify no orphan temp workspace was left behind after failed detection
        Path managedRoot = workspaceService.getManagedBaseDir();
        if (Files.exists(managedRoot)) {
            try (var stream = Files.list(managedRoot)) {
                assertEquals(0L, stream.count());
            }
        }
    }

    @Test
    void shouldHandleMissingBranchSameBranchEmptyRepoAndInvalidRepo() throws Exception {
        Path repoDir = createRepoWithBaseCommit("validation-repo");
        String defaultBranch = currentBranch(repoDir);
        GitRepository entity = registeredRepo(6L, "Validation Repo", repoDir);
        given(repositoryStore.findById(6L)).willReturn(Optional.of(entity));

        // Same branch
        assertThrows(
                ConflictDetectionException.class,
                () -> detectionService.detectConflicts(new DetectConflictRequest(6L, defaultBranch, defaultBranch))
        );

        // Missing branch
        ConflictDetectionException missingBranchEx = assertThrows(
                ConflictDetectionException.class,
                () -> detectionService.detectConflicts(
                        new DetectConflictRequest(6L, defaultBranch, "does-not-exist")
                )
        );
        assertTrue(missingBranchEx.getMessage().contains("does not exist"));

        // Empty/unborn repository
        Path emptyRepo = tempDir.resolve("empty-repo");
        Files.createDirectories(emptyRepo);
        runGit(emptyRepo, "init");
        GitRepository emptyEntity = registeredRepo(7L, "Empty Repo", emptyRepo);
        given(repositoryStore.findById(7L)).willReturn(Optional.of(emptyEntity));

        ConflictDetectionException emptyEx = assertThrows(
                ConflictDetectionException.class,
                () -> detectionService.detectConflicts(new DetectConflictRequest(7L, "main", "feature"))
        );
        assertTrue(emptyEx.getMessage().toLowerCase().contains("no commits"));

        // Invalid/missing repository directory
        GitRepository missingDirEntity = registeredRepo(8L, "Missing", tempDir.resolve("gone-dir"));
        given(repositoryStore.findById(8L)).willReturn(Optional.of(missingDirEntity));

        assertThrows(
                InvalidRepositoryException.class,
                () -> detectionService.detectConflicts(new DetectConflictRequest(8L, "main", "dev"))
        );
    }

    private AtomicReference<ConflictSession> stubSessionSave(long sessionId) {
        AtomicReference<ConflictSession> ref = new AtomicReference<>();
        given(sessionRepository.save(any(ConflictSession.class))).willAnswer(invocation -> {
            ConflictSession session = invocation.getArgument(0);
            session.setId(sessionId);
            session.setCreatedAt(LocalDateTime.now());
            long fileId = 1L;
            for (ConflictFile file : session.getFiles()) {
                file.setId(fileId++);
            }
            ref.set(session);
            return session;
        });
        return ref;
    }

    private GitRepository registeredRepo(Long id, String name, Path path) {
        GitRepository repo = new GitRepository();
        repo.setId(id);
        repo.setName(name);
        repo.setLocalPath(path.toString());
        repo.setCurrentBranch("main");
        repo.setStatus("CLEAN");
        return repo;
    }

    private Path createRepoWithBaseCommit(String folderName) throws Exception {
        Path repoDir = tempDir.resolve(folderName);
        Files.createDirectories(repoDir);
        runGit(repoDir, "init");
        runGit(repoDir, "config", "user.name", "Test User");
        runGit(repoDir, "config", "user.email", "test@example.com");
        Files.writeString(repoDir.resolve("app.txt"), "price=100\n");
        runGit(repoDir, "add", "app.txt");
        runGit(repoDir, "commit", "-m", "Base commit");
        return repoDir.toRealPath();
    }

    private String currentBranch(Path repoDir) throws Exception {
        return runGit(repoDir, "branch", "--show-current").trim();
    }

    private String headCommit(Path repoDir) throws Exception {
        return runGit(repoDir, "rev-parse", "HEAD").trim();
    }

    private String runGit(Path repoDir, String... args) throws Exception {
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
        return output;
    }
}
