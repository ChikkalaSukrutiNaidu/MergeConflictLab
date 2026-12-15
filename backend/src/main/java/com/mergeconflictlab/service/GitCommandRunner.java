package com.mergeconflictlab.service;

import java.nio.file.Path;
import java.util.List;

/**
 * Abstraction for executing Git CLI commands safely via ProcessBuilder.
 * Separating process execution allows deterministic unit testing with mocked Git outputs.
 */
@FunctionalInterface
public interface GitCommandRunner {

    GitCommandOutput run(Path repositoryPath, List<String> arguments);

    /**
     * Executes a Git command without `-C <repositoryPath>` (used for cloning into a new workspace).
     */
    default GitCommandOutput runRaw(List<String> arguments) {
        throw new UnsupportedOperationException("runRaw is not implemented by this GitCommandRunner.");
    }

    record GitCommandOutput(int exitCode, String stdout, String stderr) {
    }
}
