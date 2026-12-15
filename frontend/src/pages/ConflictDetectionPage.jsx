import { useCallback, useEffect, useState } from "react";
import {
  deleteConflictSession,
  detectConflicts,
  fetchConflictSession,
  fetchConflictSessions,
  fetchRepositories,
  fetchRepositoryDetails,
} from "../services/api";

function formatTimestamp(value) {
  if (!value) return "Unknown";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function getSessionBadgeClass(status) {
  if (status === "NO_CONFLICTS") return "badge badge-success";
  if (status === "CONFLICTS_DETECTED") return "badge badge-warning";
  return "badge badge-error";
}

function getConflictTypeBadgeClass(type) {
  if (type === "CONTENT") return "badge badge-warning";
  if (type === "ADD_ADD") return "badge badge-info";
  if (type === "MODIFY_DELETE" || type === "DELETE_MODIFY" || type === "BOTH_DELETED") {
    return "badge badge-error";
  }
  return "badge badge-neutral";
}

export default function ConflictDetectionPage({
  initialRepositoryId = null,
  onNavigateToRepositories,
}) {
  const [repositories, setRepositories] = useState([]);
  const [reposLoading, setReposLoading] = useState(true);

  const [selectedRepoId, setSelectedRepoId] = useState(
    initialRepositoryId ? String(initialRepositoryId) : ""
  );
  const [branches, setBranches] = useState([]);
  const [branchesLoading, setBranchesLoading] = useState(false);

  const [targetBranch, setTargetBranch] = useState("");
  const [sourceBranch, setSourceBranch] = useState("");

  const [detecting, setDetecting] = useState(false);
  const [error, setError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  const [sessions, setSessions] = useState([]);
  const [sessionsLoading, setSessionsLoading] = useState(true);
  const [activeSession, setActiveSession] = useState(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const loadSessions = useCallback(async () => {
    setSessionsLoading(true);
    try {
      const data = await fetchConflictSessions();
      setSessions(data);
    } catch (err) {
      setError(err.message || "Failed to load conflict sessions.");
    } finally {
      setSessionsLoading(false);
    }
  }, []);

  const loadRepositories = useCallback(async () => {
    setReposLoading(true);
    try {
      const list = await fetchRepositories();
      setRepositories(list);
      if (initialRepositoryId) {
        setSelectedRepoId(String(initialRepositoryId));
      } else if (list.length > 0 && !selectedRepoId) {
        setSelectedRepoId(String(list[0].id));
      }
    } catch (err) {
      setError(err.message || "Failed to load registered repositories.");
    } finally {
      setReposLoading(false);
    }
  }, [initialRepositoryId, selectedRepoId]);

  useEffect(() => {
    loadRepositories();
    loadSessions();
  }, [loadRepositories, loadSessions]);

  useEffect(() => {
    if (!selectedRepoId) {
      setBranches([]);
      setTargetBranch("");
      setSourceBranch("");
      return;
    }

    let cancelled = false;
    setBranchesLoading(true);
    setError("");

    fetchRepositoryDetails(selectedRepoId)
      .then((details) => {
        if (cancelled) return;
        const localBranches = details.localBranches || [];
        setBranches(localBranches);

        const defaultTarget =
          details.currentBranch && localBranches.includes(details.currentBranch)
            ? details.currentBranch
            : localBranches[0] || "";
        const defaultSource =
          localBranches.find((branch) => branch !== defaultTarget) || "";

        setTargetBranch(defaultTarget);
        setSourceBranch(defaultSource);
      })
      .catch((err) => {
        if (cancelled) return;
        setBranches([]);
        setTargetBranch("");
        setSourceBranch("");
        setError(err.message || "Failed to inspect branches for the selected repository.");
      })
      .finally(() => {
        if (!cancelled) {
          setBranchesLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [selectedRepoId]);

  const handleRunDetection = async (event) => {
    event.preventDefault();
    setError("");
    setSuccessMessage("");

    if (!selectedRepoId) {
      setError("Please select a registered repository.");
      return;
    }
    if (!targetBranch || !sourceBranch) {
      setError("Please select both a target branch and a source branch.");
      return;
    }
    if (targetBranch === sourceBranch) {
      setError("Target branch and source branch must be different.");
      return;
    }

    setDetecting(true);
    try {
      const session = await detectConflicts({
        repositoryId: Number(selectedRepoId),
        targetBranch,
        sourceBranch,
      });
      setActiveSession(session);
      setSuccessMessage(
        session.sessionStatus === "NO_CONFLICTS"
          ? `Detection completed: no merge conflicts between "${sourceBranch}" and "${targetBranch}".`
          : `Detection completed: found ${session.conflictCount} conflicted file(s) in an isolated workspace.`
      );
      await loadSessions();
    } catch (err) {
      setError(err.message || "Conflict detection failed.");
    } finally {
      setDetecting(false);
    }
  };

  const handleSelectSession = async (sessionId) => {
    setError("");
    try {
      const details = await fetchConflictSession(sessionId);
      setActiveSession(details);
    } catch (err) {
      setError(err.message || "Failed to load conflict session.");
    }
  };

  const handleDeleteSession = async (sessionId) => {
    setDeletingId(sessionId);
    setError("");
    setSuccessMessage("");
    try {
      const response = await deleteConflictSession(sessionId);
      setSessions((prev) => prev.filter((item) => item.id !== sessionId));
      if (activeSession?.id === sessionId) {
        setActiveSession(null);
      }
      setConfirmDeleteId(null);
      setSuccessMessage(response.message || "Conflict session and isolated workspace deleted.");
    } catch (err) {
      setError(err.message || "Failed to delete conflict session.");
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Conflict Detection</h1>
          <p className="subtitle">
            Test branch merges safely inside isolated temporary clones without modifying your original repository.
          </p>
        </div>
        <button
          type="button"
          className="btn-secondary"
          onClick={loadSessions}
          disabled={sessionsLoading}
        >
          {sessionsLoading ? "Refreshing..." : "Refresh Sessions"}
        </button>
      </header>

      {error && (
        <div className="alert alert-error alert-dismissible" role="alert">
          <span>
            <strong>Detection Error:</strong> {error}
          </span>
          <button type="button" className="btn-link" onClick={() => setError("")}>
            Dismiss
          </button>
        </div>
      )}

      {successMessage && (
        <div className="alert alert-success alert-dismissible" role="status">
          <span>{successMessage}</span>
          <button type="button" className="btn-link" onClick={() => setSuccessMessage("")}>
            Dismiss
          </button>
        </div>
      )}

      <section className="card">
        <div className="card-header">
          <h2>Run Isolated Merge Detection</h2>
          <span className="badge badge-info">Original Repo Untouched</span>
        </div>

        {reposLoading ? (
          <div className="empty-inline">Loading registered repositories...</div>
        ) : repositories.length === 0 ? (
          <div className="empty-state">
            <h3>No registered repositories available</h3>
            <p>Register a local Git repository in Repository Manager before running conflict detection.</p>
            {onNavigateToRepositories && (
              <button
                type="button"
                className="btn-primary"
                onClick={onNavigateToRepositories}
              >
                Go to Repository Manager
              </button>
            )}
          </div>
        ) : (
          <form onSubmit={handleRunDetection} className="detect-form">
            <div className="detect-grid">
              <div className="form-group">
                <label htmlFor="detect-repo">Registered Repository</label>
                <select
                  id="detect-repo"
                  value={selectedRepoId}
                  onChange={(e) => setSelectedRepoId(e.target.value)}
                  disabled={detecting}
                >
                  {repositories.map((repo) => (
                    <option key={repo.id} value={String(repo.id)}>
                      {repo.name} ({repo.currentBranch})
                    </option>
                  ))}
                </select>
              </div>

              <div className="form-group">
                <label htmlFor="detect-target">Target Branch (merge into)</label>
                <select
                  id="detect-target"
                  className="mono"
                  value={targetBranch}
                  onChange={(e) => setTargetBranch(e.target.value)}
                  disabled={detecting || branchesLoading || branches.length === 0}
                >
                  {branches.length === 0 ? (
                    <option value="">
                      {branchesLoading ? "Loading branches..." : "No branches found"}
                    </option>
                  ) : (
                    branches.map((branch) => (
                      <option key={`target-${branch}`} value={branch}>
                        {branch}
                      </option>
                    ))
                  )}
                </select>
              </div>

              <div className="form-group">
                <label htmlFor="detect-source">Source Branch (merge from)</label>
                <select
                  id="detect-source"
                  className="mono"
                  value={sourceBranch}
                  onChange={(e) => setSourceBranch(e.target.value)}
                  disabled={detecting || branchesLoading || branches.length === 0}
                >
                  {branches.length === 0 ? (
                    <option value="">
                      {branchesLoading ? "Loading branches..." : "No branches found"}
                    </option>
                  ) : (
                    branches.map((branch) => (
                      <option key={`source-${branch}`} value={branch}>
                        {branch}
                      </option>
                    ))
                  )}
                </select>
              </div>
            </div>

            {!branchesLoading && branches.length < 2 && selectedRepoId && (
              <div className="alert alert-warning">
                This repository currently has fewer than 2 committed local branches. At least two distinct branches are required to run merge conflict detection.
              </div>
            )}

            <div className="detect-actions">
              <span className="field-hint">
                Clones into an isolated temporary workspace, checks out Target, and runs `git merge --no-commit --no-ff`.
              </span>
              <button
                type="submit"
                className="btn-primary"
                disabled={detecting || branchesLoading || branches.length < 2}
              >
                {detecting ? "Detecting Conflicts..." : "Detect Merge Conflicts"}
              </button>
            </div>
          </form>
        )}
      </section>

      {activeSession && (
        <section className="card details-panel" aria-label="Conflict detection session result">
          <div className="card-header">
            <div>
              <h2>
                Session #{activeSession.id}: {activeSession.repositoryName}
              </h2>
              <p className="detail-path mono">
                {activeSession.sourceBranch} → {activeSession.targetBranch}
              </p>
            </div>
            <div className="action-row">
              <span className={getSessionBadgeClass(activeSession.sessionStatus)}>
                {activeSession.sessionStatus}
              </span>
              <span className="badge badge-neutral">
                {activeSession.workspaceActive ? "Workspace Kept" : "Workspace Cleaned"}
              </span>
            </div>
          </div>

          <div
            className={`alert ${
              activeSession.sessionStatus === "NO_CONFLICTS" ? "alert-success" : "alert-warning"
            }`}
          >
            {activeSession.detectionResult}
          </div>

          {activeSession.sessionStatus === "NO_CONFLICTS" ? (
            <div className="empty-state">
              <h3>Clean Merge — No Conflicts</h3>
              <p>
                Merging <span className="mono">{activeSession.sourceBranch}</span> into{" "}
                <span className="mono">{activeSession.targetBranch}</span> completed cleanly inside the isolated workspace.
              </p>
            </div>
          ) : (
            <div className="table-wrapper">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Conflicted File Path</th>
                    <th>Conflict Type</th>
                    <th>Resolution Status</th>
                  </tr>
                </thead>
                <tbody>
                  {(activeSession.files || []).map((file) => (
                    <tr key={file.id}>
                      <td className="mono">{file.relativePath}</td>
                      <td>
                        <span className={getConflictTypeBadgeClass(file.conflictType)}>
                          {file.conflictType}
                        </span>
                      </td>
                      <td>
                        <span className="badge badge-neutral">{file.resolutionStatus}</span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <div className="session-footer">
            <span className="timestamp">
              Detected at: {formatTimestamp(activeSession.createdAt)}
            </span>
            {confirmDeleteId === activeSession.id ? (
              <div className="action-row">
                <span className="muted-text">Delete session and isolated workspace?</span>
                <button
                  type="button"
                  className="btn-danger"
                  onClick={() => handleDeleteSession(activeSession.id)}
                  disabled={deletingId === activeSession.id}
                >
                  {deletingId === activeSession.id ? "Deleting..." : "Confirm Delete"}
                </button>
                <button
                  type="button"
                  className="btn-secondary"
                  onClick={() => setConfirmDeleteId(null)}
                  disabled={deletingId === activeSession.id}
                >
                  Cancel
                </button>
              </div>
            ) : (
              <button
                type="button"
                className="btn-danger-outline"
                onClick={() => setConfirmDeleteId(activeSession.id)}
              >
                Delete Session
              </button>
            )}
          </div>
        </section>
      )}

      <section className="card">
        <div className="card-header">
          <h2>Detection Sessions</h2>
          <span className="badge badge-neutral">{sessions.length} Saved</span>
        </div>

        {sessionsLoading ? (
          <div className="empty-inline">Loading saved detection sessions...</div>
        ) : sessions.length === 0 ? (
          <div className="empty-state">
            <h3>No detection sessions yet</h3>
            <p>Select a repository and two branches above to run your first isolated merge check.</p>
          </div>
        ) : (
          <div className="table-wrapper">
            <table className="data-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Repository</th>
                  <th>Branches</th>
                  <th>Result</th>
                  <th>Conflicts</th>
                  <th>Created</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {sessions.map((session) => (
                  <tr
                    key={session.id}
                    className={activeSession?.id === session.id ? "row-selected" : ""}
                  >
                    <td className="mono">#{session.id}</td>
                    <td>{session.repositoryName}</td>
                    <td className="mono">
                      {session.sourceBranch} → {session.targetBranch}
                    </td>
                    <td>
                      <span className={getSessionBadgeClass(session.sessionStatus)}>
                        {session.sessionStatus}
                      </span>
                    </td>
                    <td>{session.conflictCount}</td>
                    <td>{formatTimestamp(session.createdAt)}</td>
                    <td>
                      <div className="action-row">
                        <button
                          type="button"
                          className="btn-secondary"
                          onClick={() => handleSelectSession(session.id)}
                        >
                          Inspect
                        </button>
                        <button
                          type="button"
                          className="btn-danger-outline"
                          onClick={() => handleDeleteSession(session.id)}
                          disabled={deletingId === session.id}
                        >
                          {deletingId === session.id ? "..." : "Delete"}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}
