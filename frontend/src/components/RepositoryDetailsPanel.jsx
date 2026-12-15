function formatTimestamp(value) {
  if (!value) {
    return "Never";
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

export default function RepositoryDetailsPanel({
  repository,
  loading,
  refreshing,
  onRefresh,
  onClose,
}) {
  if (!repository && !loading) {
    return null;
  }

  const branches = repository?.localBranches || [];
  const changes = repository?.workingTreeChanges || [];

  const getStatusBadgeClass = (status) => {
    if (status === "CLEAN") return "badge badge-success";
    if (status === "MODIFIED") return "badge badge-warning";
    return "badge badge-error";
  };

  return (
    <section className="card details-panel" aria-label="Selected repository details">
      <div className="card-header">
        <div>
          <h2>{loading ? "Loading Repository Details..." : repository.name}</h2>
          {repository?.localPath && (
            <p className="detail-path mono">{repository.localPath}</p>
          )}
        </div>
        <div className="action-row">
          {repository && (
            <button
              type="button"
              className="btn-secondary"
              onClick={() => onRefresh(repository.id)}
              disabled={refreshing || loading}
            >
              {refreshing ? "Refreshing..." : "Refresh"}
            </button>
          )}
          <button
            type="button"
            className="btn-secondary"
            onClick={onClose}
            aria-label="Close details panel"
          >
            Close
          </button>
        </div>
      </div>

      {loading ? (
        <div className="empty-inline">Inspecting repository branches and working tree...</div>
      ) : (
        <>
          <div className="status-grid">
            <div className="status-item">
              <span className="status-label">Current Branch</span>
              <span className="status-value mono">{repository.currentBranch}</span>
            </div>
            <div className="status-item">
              <span className="status-label">Working Tree Status</span>
              <span>
                <span className={getStatusBadgeClass(repository.status)}>
                  {repository.status}
                </span>
              </span>
            </div>
            <div className="status-item">
              <span className="status-label">Local Branches</span>
              <span className="status-value">{branches.length}</span>
            </div>
            <div className="status-item">
              <span className="status-label">Last Checked</span>
              <span className="status-value">{formatTimestamp(repository.lastCheckedAt)}</span>
            </div>
          </div>

          <div className="details-columns">
            <div className="details-box">
              <h3>Local Branches</h3>
              {branches.length === 0 ? (
                <p className="muted-text">
                  No committed local branches found (repository may have no commits yet).
                </p>
              ) : (
                <ul className="branch-list">
                  {branches.map((branch) => {
                    const isCurrent = branch === repository.currentBranch;
                    return (
                      <li
                        key={branch}
                        className={`branch-item mono ${isCurrent ? "branch-item-current" : ""}`}
                      >
                        <span>{branch}</span>
                        {isCurrent && <span className="badge badge-info">current</span>}
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>

            <div className="details-box">
              <h3>Working Tree Changes</h3>
              {repository.status === "UNAVAILABLE" ? (
                <p className="muted-text">
                  The directory on disk is currently unreachable or no longer a valid Git repository.
                </p>
              ) : changes.length === 0 ? (
                <p className="muted-text">Working tree is clean. No uncommitted changes.</p>
              ) : (
                <ul className="change-list mono">
                  {changes.map((line, idx) => (
                    <li key={`${line}-${idx}`} className="change-item">
                      {line}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        </>
      )}
    </section>
  );
}
