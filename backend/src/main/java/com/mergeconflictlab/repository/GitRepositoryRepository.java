package com.mergeconflictlab.repository;

import com.mergeconflictlab.entity.GitRepository;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Data access layer for registered local Git repositories.
 */
public interface GitRepositoryRepository extends JpaRepository<GitRepository, Long> {

    boolean existsByLocalPathIgnoreCase(String localPath);

    List<GitRepository> findAllByOrderByCreatedAtDesc();
}
