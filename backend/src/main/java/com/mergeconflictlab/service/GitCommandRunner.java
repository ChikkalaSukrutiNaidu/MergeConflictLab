package com.mergeconflictlab.service;

import java.nio.file.Path;
import java.util.List;

/**
 * Abstraction for executing read-only Git CLI commands in a target directory.
 * Separating process execution allows deterministic unit testing with mocked Git outputs.
 */
@FunctionalInterface
public interface GitCommandRunner {

    GitCommandOutput run(Path repositoryPath, List<String> arguments);

    record GitCommandOutput(int exitCode, String stdout, String stderr) {
    }
}
