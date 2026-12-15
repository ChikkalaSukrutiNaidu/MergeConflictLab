package com.mergeconflictlab.repository;

import com.mergeconflictlab.entity.ConflictFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for conflicted files detected inside a session.
 */
public interface ConflictFileRepository extends JpaRepository<ConflictFile, Long> {

    List<ConflictFile> findBySessionIdOrderByIdAsc(Long sessionId);

    Optional<ConflictFile> findByIdAndSessionId(Long id, Long sessionId);
}
