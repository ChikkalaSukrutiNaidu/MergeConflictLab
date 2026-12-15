package com.mergeconflictlab.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.UUID;

/**
 * Creates and safely deletes isolated temporary workspace directories for conflict detection.
 * All workspace operations are strictly confined to an application-managed root directory.
 */
@Service
public class ConflictWorkspaceService {

    private final Path managedBaseDir;

    public ConflictWorkspaceService(
            @Value("${app.workspace.base-dir:}") String configuredBaseDir
    ) {
        Path base = (configuredBaseDir == null || configuredBaseDir.isBlank())
                ? Path.of(System.getProperty("java.io.tmpdir"), "mergeconflictlab-workspaces")
                : Path.of(configuredBaseDir.trim());
        this.managedBaseDir = base.toAbsolutePath().normalize();
    }

    public Path getManagedBaseDir() {
        return managedBaseDir;
    }

    /**
     * Allocates a unique workspace path inside the managed base directory.
     */
    public Path allocateWorkspacePath() {
        try {
            Files.createDirectories(managedBaseDir);
            Path workspace = managedBaseDir.resolve("session-" + UUID.randomUUID()).normalize();
            if (!isManagedWorkspacePath(workspace)) {
                throw new IllegalStateException("Allocated workspace path escaped managed root.");
            }
            return workspace;
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to initialize temporary workspace directory.", ex);
        }
    }

    /**
     * Checks whether a stored workspace path exists on disk inside the managed directory.
     */
    public boolean workspaceExists(String workspaceLocation) {
        if (workspaceLocation == null || workspaceLocation.isBlank()) {
            return false;
        }
        try {
            Path candidate = Path.of(workspaceLocation).toAbsolutePath().normalize();
            return isManagedWorkspacePath(candidate) && Files.isDirectory(candidate);
        } catch (InvalidPathException ex) {
            return false;
        }
    }

    /**
     * Verifies that a path is strictly inside the application-managed workspace directory
     * so cleanup can never affect a user's original registered repository.
     */
    public boolean isManagedWorkspacePath(Path candidate) {
        if (candidate == null) {
            return false;
        }
        Path normalized = candidate.toAbsolutePath().normalize();
        return normalized.startsWith(managedBaseDir) && !normalized.equals(managedBaseDir);
    }

    /**
     * Safely removes a managed workspace directory, clearing Windows read-only flags on Git pack files.
     * Refuses to delete any path outside the application-managed base directory.
     */
    public void deleteWorkspaceSafely(String workspaceLocation) {
        if (workspaceLocation == null || workspaceLocation.isBlank()) {
            return;
        }
        Path candidate;
        try {
            candidate = Path.of(workspaceLocation).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            return;
        }
        deleteWorkspaceSafely(candidate);
    }

    /**
     * Safely removes a managed workspace directory.
     */
    public void deleteWorkspaceSafely(Path workspacePath) {
        if (workspacePath == null) {
            return;
        }
        Path normalized = workspacePath.toAbsolutePath().normalize();
        if (!isManagedWorkspacePath(normalized)) {
            throw new IllegalArgumentException(
                    "Refusing to delete directory outside managed workspace root."
            );
        }
        if (!Files.exists(normalized)) {
            return;
        }

        try {
            Files.walkFileTree(normalized, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    clearReadOnly(file);
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    clearReadOnly(dir);
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to clean up temporary workspace directory.", ex);
        }
    }

    private void clearReadOnly(Path path) {
        try {
            DosFileAttributeView dosView = Files.getFileAttributeView(path, DosFileAttributeView.class);
            if (dosView != null) {
                dosView.setReadOnly(false);
            }
        } catch (IOException ignored) {
            // Best-effort attribute reset for Windows Git object files
        }
    }
}
