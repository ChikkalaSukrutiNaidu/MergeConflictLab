package com.mergeconflictlab.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Represents a single conflicted file detected during a ConflictSession.
 */
@Entity
@Table(name = "conflicting_files")
public class ConflictFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private ConflictSession session;

    @Column(name = "relative_path", nullable = false, length = 500)
    private String relativePath;

    @Column(name = "conflict_type", nullable = false, length = 60)
    private String conflictType;

    @Column(name = "resolution_status", nullable = false, length = 40)
    private String resolutionStatus = "UNRESOLVED";

    public ConflictFile() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ConflictSession getSession() {
        return session;
    }

    public void setSession(ConflictSession session) {
        this.session = session;
    }

    public String getRelativePath() {
        return relativePath;
    }

    public void setRelativePath(String relativePath) {
        this.relativePath = relativePath;
    }

    public String getConflictType() {
        return conflictType;
    }

    public void setConflictType(String conflictType) {
        this.conflictType = conflictType;
    }

    public String getResolutionStatus() {
        return resolutionStatus;
    }

    public void setResolutionStatus(String resolutionStatus) {
        this.resolutionStatus = resolutionStatus;
    }
}
