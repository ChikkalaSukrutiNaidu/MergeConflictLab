package com.mergeconflictlab.repository;

import com.mergeconflictlab.entity.ConflictSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for merge conflict detection sessions.
 */
public interface ConflictSessionRepository extends JpaRepository<ConflictSession, Long> {

    @EntityGraph(attributePaths = {"repository", "files"})
    List<ConflictSession> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"repository", "files"})
    List<ConflictSession> findByRepositoryIdOrderByCreatedAtDesc(Long repositoryId);

    @EntityGraph(attributePaths = {"repository", "files"})
    Optional<ConflictSession> findWithDetailsById(Long id);

    List<ConflictSession> findByRepositoryId(Long repositoryId);
}
