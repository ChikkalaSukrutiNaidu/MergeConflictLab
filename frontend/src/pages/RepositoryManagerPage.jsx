import { useCallback, useEffect, useState } from "react";
import AddRepositoryModal from "../components/AddRepositoryModal";
import RepositoryDetailsPanel from "../components/RepositoryDetailsPanel";
import {
  deleteRepository,
  fetchRepositories,
  fetchRepositoryDetails,
  refreshRepository,
  registerRepository,
} from "../services/api";

function formatTimestamp(value) {
  if (!value) return "Never";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

export default function RepositoryManagerPage({ onDetectConflicts }) {
  const [repositories, setRepositories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [selectedRepo, setSelectedRepo] = useState(null);
  const [detailsLoading, setDetailsLoading] = useState(false);

  const [refreshingId, setRefreshingId] = useState(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const loadRepositories = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const list = await fetchRepositories();
      setRepositories(list);
    } catch (err) {
      setError(err.message || "Failed to load repositories.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadRepositories();
  }, [loadRepositories]);

  const handleRegister = async (payload) => {
    const created = await registerRepository(payload);
    setSuccessMessage(`Registered "${created.name}" on branch "${created.currentBranch}".`);
    setError("");
    setSelectedRepo(created);
    await loadRepositories();
  };

  const handleSelectRepository = async (id) => {
    setDetailsLoading(true);
    setError("");
    try {
      const details = await fetchRepositoryDetails(id);
      setSelectedRepo(details);
    } catch (err) {
      setError(err.message || "Failed to load repository details.");
    } finally {
      setDetailsLoading(false);
    }
  };

  const handleRefresh = async (id) => {
    setRefreshingId(id);
    setError("");
    setSuccessMessage("");
    try {
      const updated = await refreshRepository(id);
      setRepositories((prev) =>
        prev.map((repo) => (repo.id === id ? { ...repo, ...updated } : repo))
      );
      if (selectedRepo?.id === id) {
        setSelectedRepo(updated);
      }
      setSuccessMessage(
        `Refreshed "${updated.name}" (${updated.currentBranch}, ${updated.status}).`
      );
    } catch (err) {
      setError(err.message || "Failed to refresh repository.");
    } finally {
      setRefreshingId(null);
    }
  };

  const handleDelete = async (repo) => {
    setDeletingId(repo.id);
    setError("");
    setSuccessMessage("");
    try {
      const result = await deleteRepository(repo.id);
      setRepositories((prev) => prev.filter((item) => item.id !== repo.id));
      if (selectedRepo?.id === repo.id) {
        setSelectedRepo(null);
      }
      setConfirmDeleteId(null);
      setSuccessMessage(
        result.message || `Removed "${repo.name}" registration. Local files were preserved.`
      );
    } catch (err) {
      setError(err.message || "Failed to remove repository registration.");
    } finally {
      setDeletingId(null);
    }
  };

  const cleanCount = repositories.filter((r) => r.status === "CLEAN").length;
  const modifiedCount = repositories.filter((r) => r.status === "MODIFIED").length;
  const uniqueBranchCount = new Set(repositories.map((r) => r.currentBranch).filter(Boolean)).size;

  const getStatusBadgeClass = (status) => {
    if (status === "CLEAN") return "badge badge-success";
    if (status === "MODIFIED") return "badge badge-warning";
    return "badge badge-error";
  };

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Repository Manager</h1>
          <p className="subtitle">
            Register and inspect local Git repositories safely in read-only mode.
          </p>
        </div>
        <div className="action-row">
          <button
            type="button"
            className="btn-secondary"
            onClick={loadRepositories}
            disabled={loading}
          >
            {loading ? "Loading..." : "Reload List"}
          </button>
          <button
            type="button"
            className="btn-primary"
            onClick={() => setIsAddModalOpen(true)}
          >
            + Add Repository
          </button>
        </div>
      </header>

      <section className="summary-grid" aria-label="Repository dashboard summary">
        <div className="summary-card">
          <span className="status-label">Registered Repositories</span>
          <span className="summary-number">{repositories.length}</span>
        </div>
        <div className="summary-card">
          <span className="status-label">Clean Working Trees</span>
          <span className="summary-number text-success">{cleanCount}</span>
        </div>
        <div className="summary-card">
          <span className="status-label">Modified Working Trees</span>
          <span className="summary-number text-warning">{modifiedCount}</span>
        </div>
        <div className="summary-card">
          <span className="status-label">Active Branches</span>
          <span className="summary-number">{uniqueBranchCount}</span>
        </div>
      </section>

      {error && (
        <div className="alert alert-error alert-dismissible" role="alert">
          <span>
            <strong>Error:</strong> {error}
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

      {(selectedRepo || detailsLoading) && (
        <RepositoryDetailsPanel
          repository={selectedRepo}
          loading={detailsLoading}
          refreshing={selectedRepo ? refreshingId === selectedRepo.id : false}
          onRefresh={handleRefresh}
          onClose={() => setSelectedRepo(null)}
        />
      )}

      <section className="card">
        <div className="card-header">
          <h2>Registered Local Repositories</h2>
          <span className="badge badge-neutral">Read-Only Git Inspection</span>
        </div>

        {loading ? (
          <div className="empty-state">
            <p>Loading registered repositories...</p>
          </div>
        ) : repositories.length === 0 ? (
          <div className="empty-state">
            <h3>No repositories registered yet</h3>
            <p>
              Click <strong>+ Add Repository</strong> to connect an existing local Git repository folder.
            </p>
            <button
              type="button"
              className="btn-primary"
              onClick={() => setIsAddModalOpen(true)}
            >
              + Add Your First Repository
            </button>
          </div>
        ) : (
          <div className="repo-grid">
            {repositories.map((repo) => {
              const isSelected = selectedRepo?.id === repo.id;
              const isRefreshing = refreshingId === repo.id;
              const isConfirmingDelete = confirmDeleteId === repo.id;
              const isDeleting = deletingId === repo.id;

              return (
                <article
                  key={repo.id}
                  className={`repo-card ${isSelected ? "repo-card-selected" : ""}`}
                >
                  <div className="repo-card-top">
                    <div>
                      <h3 className="repo-name">{repo.name}</h3>
                      <p className="repo-path mono" title={repo.localPath}>
                        {repo.localPath}
                      </p>
                    </div>
                    <span className={getStatusBadgeClass(repo.status)}>{repo.status}</span>
                  </div>

                  <div className="repo-meta">
                    <div>
                      <span className="meta-label">Branch:</span>{" "}
                      <span className="branch-pill mono">{repo.currentBranch}</span>
                    </div>
                    <div className="meta-time">
                      Last checked: {formatTimestamp(repo.lastCheckedAt)}
                    </div>
                  </div>

                  {isConfirmingDelete ? (
                    <div className="confirm-delete-box">
                      <p>
                        Remove registration for <strong>{repo.name}</strong>? Local files on disk will NOT be deleted.
                      </p>
                      <div className="action-row">
                        <button
                          type="button"
                          className="btn-danger"
                          onClick={() => handleDelete(repo)}
                          disabled={isDeleting}
                        >
                          {isDeleting ? "Removing..." : "Confirm Remove"}
                        </button>
                        <button
                          type="button"
                          className="btn-secondary"
                          onClick={() => setConfirmDeleteId(null)}
                          disabled={isDeleting}
                        >
                          Cancel
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div className="repo-card-actions">
                      {onDetectConflicts && (
                        <button
                          type="button"
                          className="btn-primary"
                          onClick={() => onDetectConflicts(repo.id)}
                        >
                          Detect Conflicts
                        </button>
                      )}
                      <button
                        type="button"
                        className="btn-secondary"
                        onClick={() => handleSelectRepository(repo.id)}
                      >
                        {isSelected ? "Inspecting" : "View Details"}
                      </button>
                      <button
                        type="button"
                        className="btn-secondary"
                        onClick={() => handleRefresh(repo.id)}
                        disabled={isRefreshing}
                      >
                        {isRefreshing ? "Refreshing..." : "Refresh"}
                      </button>
                      <button
                        type="button"
                        className="btn-danger-outline"
                        onClick={() => setConfirmDeleteId(repo.id)}
                      >
                        Remove
                      </button>
                    </div>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </section>

      <AddRepositoryModal
        isOpen={isAddModalOpen}
        onClose={() => setIsAddModalOpen(false)}
        onRegister={handleRegister}
      />
    </>
  );
}
