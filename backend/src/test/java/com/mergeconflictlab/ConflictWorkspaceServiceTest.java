package com.mergeconflictlab;

import com.mergeconflictlab.service.ConflictWorkspaceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConflictWorkspaceServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldAllocateAndSafelyDeleteManagedWorkspaceIncludingReadOnlyFiles() throws Exception {
        ConflictWorkspaceService service = new ConflictWorkspaceService(
                tempDir.resolve("workspaces").toString()
        );

        Path workspace = service.allocateWorkspacePath();
        Files.createDirectories(workspace.resolve(".git/objects/pack"));
        Path readOnlyPack = workspace.resolve(".git/objects/pack/pack-test.idx");
        Files.writeString(readOnlyPack, "pack-data");

        DosFileAttributeView dosView = Files.getFileAttributeView(readOnlyPack, DosFileAttributeView.class);
        if (dosView != null) {
            dosView.setReadOnly(true);
        }

        assertTrue(service.isManagedWorkspacePath(workspace));
        assertTrue(service.workspaceExists(workspace.toString()));

        service.deleteWorkspaceSafely(workspace);

        assertFalse(Files.exists(workspace));
    }

    @Test
    void shouldRefuseToDeleteDirectoryOutsideManagedWorkspaceRoot() throws Exception {
        ConflictWorkspaceService service = new ConflictWorkspaceService(
                tempDir.resolve("workspaces").toString()
        );

        Path originalUserRepo = tempDir.resolve("user-original-repo");
        Files.createDirectories(originalUserRepo);
        Path importantFile = originalUserRepo.resolve("Main.java");
        Files.writeString(importantFile, "public class Main {}");

        assertFalse(service.isManagedWorkspacePath(originalUserRepo));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.deleteWorkspaceSafely(originalUserRepo.toString())
        );

        assertTrue(Files.exists(originalUserRepo));
        assertTrue(Files.exists(importantFile));
    }
}
