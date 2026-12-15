
package com.mergeconflictlab.service;

import com.mergeconflictlab.exception.GitCommandException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Executes Git CLI commands safely via ProcessBuilder
 * with argument lists and strict timeouts.
 */
@Component
public class ProcessBuilderGitCommandRunner implements GitCommandRunner {

    private static final long DEFAULT_TIMEOUT_SECONDS = 15L;
    private static final long CLONE_TIMEOUT_SECONDS = 45L;

    @Override
    public GitCommandOutput run(
            Path repositoryPath, List<String> arguments) {

        List<String> command = new ArrayList<>();

        command.add("git");
        command.add("-C");
        command.add(repositoryPath.toString());
        command.addAll(arguments);

        return execute(command, DEFAULT_TIMEOUT_SECONDS);
    }

    @Override
    public GitCommandOutput runRaw(List<String> arguments) {

        List<String> command = new ArrayList<>();

        command.add("git");
        command.addAll(arguments);

        return execute(command, CLONE_TIMEOUT_SECONDS);
    }

    private GitCommandOutput execute(
            List<String> command, long timeoutSeconds) {

        ProcessBuilder processBuilder = new ProcessBuilder(command);

        processBuilder.environment().put(
                "GIT_TERMINAL_PROMPT", "0");

        Process process;

        try {
            process = processBuilder.start();

        } catch (IOException ex) {

            throw new GitCommandException(
                    "Git CLI is not installed or is not available on PATH.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        CompletableFuture<String> stdoutFuture =
                CompletableFuture.supplyAsync(
                        () -> readStream(process.getInputStream()));

        CompletableFuture<String> stderrFuture =
                CompletableFuture.supplyAsync(
                        () -> readStream(process.getErrorStream()));

        try {

            boolean finished = process.waitFor(
                    timeoutSeconds, TimeUnit.SECONDS);

            if (!finished) {

                process.destroyForcibly();

                throw new GitCommandException(
                        "Git command timed out after "
                                + timeoutSeconds + " seconds.",
                        HttpStatus.GATEWAY_TIMEOUT
                );
            }

            String stdout = stdoutFuture.get();
            String stderr = stderrFuture.get();

            return new GitCommandOutput(
                    process.exitValue(),
                    stdout,
                    stderr
            );

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();
            process.destroyForcibly();

            throw new GitCommandException(
                    "Git command execution was interrupted.",
                    HttpStatus.INTERNAL_SERVER_ERROR
            );

        } catch (ExecutionException ex) {

            throw new GitCommandException(
                    "Failed to read output from Git process.",
                    HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }

    /**
     * Reads process output and detects UTF-16 BOM markers
     * before falling back to UTF-8.
     */
    private String readStream(InputStream stream) {

        try (InputStream input = stream) {

            byte[] bytes = input.readAllBytes();

            if (bytes.length >= 2) {

                // UTF-16 Little Endian
                if ((bytes[0] & 0xFF) == 0xFF
                        && (bytes[1] & 0xFF) == 0xFE) {

                    return new String(
                            bytes,
                            2,
                            bytes.length - 2,
                            StandardCharsets.UTF_16LE
                    );
                }

                // UTF-16 Big Endian
                if ((bytes[0] & 0xFF) == 0xFE
                        && (bytes[1] & 0xFF) == 0xFF) {

                    return new String(
                            bytes,
                            2,
                            bytes.length - 2,
                            StandardCharsets.UTF_16BE
                    );
                }
            }

            // Ordinary UTF-8 output
            return new String(bytes, StandardCharsets.UTF_8);

        } catch (IOException ex) {

            return "";
        }
    }
}
