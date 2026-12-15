package com.mergeconflictlab;

import com.mergeconflictlab.dto.ApiMessageResponse;
import com.mergeconflictlab.dto.RegisterRepositoryRequest;
import com.mergeconflictlab.dto.RepositoryResponse;
import com.mergeconflictlab.entity.ConflictSession;
import com.mergeconflictlab.entity.GitRepository;
import com.mergeconflictlab.exception.DuplicateRepositoryException;
import com.mergeconflictlab.exception.InvalidRepositoryException;
import com.mergeconflictlab.exception.ResourceNotFoundException;
import com.mergeconflictlab.repository.ConflictSessionRepository;
import com.mergeconflictlab.repository.GitRepositoryRepository;
import com.mergeconflictlab.service.ConflictWorkspaceService;
import com.mergeconflictlab.service.GitService;
import com.mergeconflictlab.service.ProcessBuilderGitCommandRunner;
import com.mergeconflictlab.service.RepositoryService;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RepositoryServiceTest {

    @Mock
    private GitRepositoryRepository repositoryStore;

    @Mock
    private ConflictSessionRepository conflictSessionRepository;

    private ConflictWorkspaceService workspaceService;
    private RepositoryService repositoryService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        GitService gitService = new GitService(new ProcessBuilderGitCommandRunner());
        workspaceService = new ConflictWorkspaceService(tempDir.resolve("managed-workspaces").toString());
        repositoryService = new RepositoryService(
                repositoryStore,
                conflictSessionRepository,
                gitService,
                workspaceService
        );
    }

    @Test
    void shouldRegisterValidGitRepository() throws Exception {
        Path repoDir = tempDir.resolve("valid-project");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);

        String realPath = repoDir.toRealPath().toString();
        given(repositoryStore.existsByLocalPathIgnoreCase(realPath)).willReturn(false);
        given(repositoryStore.save(any(GitRepository.class))).willAnswer(invocation -> {
            GitRepository saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        RepositoryResponse response = repositoryService.registerRepository(
                new RegisterRepositoryRequest("Sample Project", repoDir.toString())
        );

        assertEquals(1L, response.id());
        assertEquals("Sample Project", response.name());
        assertEquals(realPath, response.localPath());
        assertEquals("CLEAN", response.status());
        assertTrue(response.localBranches().contains(response.currentBranch()));
    }

    @Test
    void shouldRejectBlankNameOrInvalidDirectory() {
        assertThrows(
                InvalidRepositoryException.class,
                () -> repositoryService.registerRepository(new RegisterRepositoryRequest("  ", tempDir.toString()))
        );

        assertThrows(
                InvalidRepositoryException.class,
                () -> repositoryService.registerRepository(
                        new RegisterRepositoryRequest("Missing", tempDir.resolve("missing").toString())
                )
        );
    }

    @Test
    void shouldRejectNonGitDirectory() throws Exception {
        Path nonGitDir = tempDir.resolve("not-git");
        Files.createDirectories(nonGitDir);

        String realPath = nonGitDir.toRealPath().toString();
        given(repositoryStore.existsByLocalPathIgnoreCase(realPath)).willReturn(false);

        assertThrows(
                InvalidRepositoryException.class,
                () -> repositoryService.registerRepository(new RegisterRepositoryRequest("NonGit", nonGitDir.toString()))
        );
    }

    @Test
    void shouldRejectDuplicateRepositoryRegistration() throws Exception {
        Path repoDir = tempDir.resolve("dup-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);

        String realPath = repoDir.toRealPath().toString();
        given(repositoryStore.existsByLocalPathIgnoreCase(realPath)).willReturn(true);

        assertThrows(
                DuplicateRepositoryException.class,
                () -> repositoryService.registerRepository(new RegisterRepositoryRequest("Dup", repoDir.toString()))
        );
    }

    @Test
    void shouldListAndFetchRepositoryDetails() throws Exception {
        Path repoDir = tempDir.resolve("details-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);

        GitRepository entity = buildEntity(10L, "Details Repo", repoDir.toRealPath().toString());
        given(repositoryStore.findAllByOrderByCreatedAtDesc()).willReturn(List.of(entity));
        given(repositoryStore.findById(10L)).willReturn(Optional.of(entity));
        given(repositoryStore.findById(999L)).willReturn(Optional.empty());

        List<RepositoryResponse> list = repositoryService.listRepositories();
        assertEquals(1, list.size());
        assertEquals("Details Repo", list.get(0).name());

        RepositoryResponse details = repositoryService.getRepository(10L);
        assertEquals(10L, details.id());
        assertEquals("CLEAN", details.status());
        assertTrue(details.localBranches().contains(details.currentBranch()));

        assertThrows(ResourceNotFoundException.class, () -> repositoryService.getRepository(999L));
    }

    @Test
    void shouldRefreshRepositoryBranchAndStatus() throws Exception {
        Path repoDir = tempDir.resolve("refresh-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);
        runGit(repoDir, "checkout", "-b", "feature/refresh-test");
        Files.writeString(repoDir.resolve("dirty.txt"), "modified");

        GitRepository entity = buildEntity(5L, "Refresh Repo", repoDir.toRealPath().toString());
        entity.setCurrentBranch("main");
        entity.setStatus("CLEAN");

        given(repositoryStore.findById(5L)).willReturn(Optional.of(entity));
        given(repositoryStore.save(any(GitRepository.class))).willAnswer(invocation -> invocation.getArgument(0));

        RepositoryResponse refreshed = repositoryService.refreshRepository(5L);

        assertEquals("feature/refresh-test", refreshed.currentBranch());
        assertEquals("MODIFIED", refreshed.status());
        assertTrue(refreshed.localBranches().contains("feature/refresh-test"));
        assertTrue(refreshed.workingTreeChanges().stream().anyMatch(c -> c.contains("dirty.txt")));
    }

    @Test
    void shouldRemoveRegistrationAndAssociatedWorkspacesWithoutDeletingOriginalFiles() throws Exception {
        Path repoDir = tempDir.resolve("safe-delete-repo");
        Files.createDirectories(repoDir);
        initRepoWithCommit(repoDir);
        Path trackedFile = repoDir.resolve("README.md");

        Path managedSessionWorkspace = workspaceService.allocateWorkspacePath();
        Files.createDirectories(managedSessionWorkspace);
        Files.writeString(managedSessionWorkspace.resolve("temp.txt"), "isolated");

        ConflictSession session = new ConflictSession();
        session.setId(42L);
        session.setWorkspaceLocation(managedSessionWorkspace.toString());

        GitRepository entity = buildEntity(7L, "Safe Delete", repoDir.toRealPath().toString());
        given(repositoryStore.findById(7L)).willReturn(Optional.of(entity));
        given(conflictSessionRepository.findByRepositoryId(7L)).willReturn(List.of(session));

        ApiMessageResponse response = repositoryService.deleteRepository(7L);

        verify(conflictSessionRepository).deleteAll(List.of(session));
        verify(repositoryStore).delete(entity);
        assertEquals(7L, response.id());
        assertFalse(Files.exists(managedSessionWorkspace), "Managed session workspace should be cleaned up");
        assertTrue(Files.exists(repoDir), "Repository directory on disk must NOT be deleted");
        assertTrue(Files.exists(trackedFile), "Repository files on disk must NOT be deleted");
    }

    private GitRepository buildEntity(Long id, String name, String path) {
        GitRepository repo = new GitRepository();
        repo.setId(id);
        repo.setName(name);
        repo.setLocalPath(path);
        repo.setCurrentBranch("main");
        repo.setStatus("CLEAN");
        repo.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        repo.setLastCheckedAt(LocalDateTime.now().minusMinutes(5));
        return repo;
    }

    private void initRepoWithCommit(Path repoDir) throws Exception {
        runGit(repoDir, "init");
        runGit(repoDir, "config", "user.name", "Test User");
        runGit(repoDir, "config", "user.email", "test@example.com");
        Files.writeString(repoDir.resolve("README.md"), "# Test\n");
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
