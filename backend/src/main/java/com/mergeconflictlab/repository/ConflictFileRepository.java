package com.mergeconflictlab.repository;

import com.mergeconflictlab.entity.ConflictFile;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConflictFileRepository extends JpaRepository<ConflictFile, Long> {

    List<ConflictFile> findBySessionId(Long sessionId);

    List<ConflictFile> findBySessionIdOrderByIdAsc(Long sessionId);

    Optional<ConflictFile> findByIdAndSessionId(Long id, Long sessionId);

}