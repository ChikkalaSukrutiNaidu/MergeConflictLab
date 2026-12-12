import { useCallback, useEffect, useState } from "react";
import { fetchHealthStatus } from "../services/api";

export default function HomePage() {
  const [health, setHealth] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadHealth = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await fetchHealthStatus();
      setHealth(data);
    } catch (err) {
      setHealth(null);
      setError(err.message || "Failed to connect to backend.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadHealth();
  }, [loadHealth]);

  const isHealthy = health?.status === "UP" && health?.database === "UP";
  const isDegraded = health && !isHealthy;

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">MC</div>
          <div>
            <div className="brand-title">MergeConflict Lab</div>
            <div className="brand-subtitle">Phase 1 Foundation</div>
          </div>
        </div>

        <nav className="nav-section" aria-label="Primary navigation">
          <div className="nav-label">Active</div>
          <div className="nav-item nav-item-active">System Overview</div>

          <div className="nav-label">Upcoming Phases</div>
          <div className="nav-item nav-item-muted">Repository Manager (Phase 2)</div>
          <div className="nav-item nav-item-muted">Conflict Workspace (Phase 3)</div>
          <div className="nav-item nav-item-muted">Resolution Editor (Phase 4)</div>
          <div className="nav-item nav-item-muted">AI Assistant (Phase 5)</div>
          <div className="nav-item nav-item-muted">Validation & History (Phase 6)</div>
        </nav>
      </aside>

      <main className="main-content">
        <header className="page-header">
          <div>
            <h1>MergeConflict Lab</h1>
            <p className="subtitle">
              AI-Powered Interactive Git Merge Conflict Resolution Platform
            </p>
          </div>
          <button
            type="button"
            className="btn-primary"
            onClick={loadHealth}
            disabled={loading}
          >
            {loading ? "Checking..." : "Refresh Health Check"}
          </button>
        </header>

        <section className="card">
          <div className="card-header">
            <h2>Backend &amp; Database Connectivity</h2>
            {loading && <span className="badge badge-neutral">Checking</span>}
            {!loading && isHealthy && <span className="badge badge-success">Connected</span>}
            {!loading && isDegraded && <span className="badge badge-warning">Degraded</span>}
            {!loading && error && <span className="badge badge-error">Unreachable</span>}
          </div>

          {error && (
            <div className="alert alert-error" role="alert">
              <strong>Backend Connection Error:</strong> {error}
            </div>
          )}

          {isDegraded && (
            <div className="alert alert-warning" role="alert">
              <strong>Database Not Ready:</strong> {health.message}
            </div>
          )}

          {isHealthy && (
            <div className="alert alert-success">
              <strong>System Ready:</strong> {health.message}
            </div>
          )}

          <div className="status-grid">
            <div className="status-item">
              <span className="status-label">Application</span>
              <span className="status-value">
                {health?.application || "MergeConflict Lab Backend"}
              </span>
            </div>
            <div className="status-item">
              <span className="status-label">API Status</span>
              <span className="status-value mono">
                {loading ? "..." : health?.status || "OFFLINE"}
              </span>
            </div>
            <div className="status-item">
              <span className="status-label">MySQL Status</span>
              <span className="status-value mono">
                {loading ? "..." : health?.database || "UNKNOWN"}
              </span>
            </div>
            <div className="status-item">
              <span className="status-label">Database Schema</span>
              <span className="status-value mono">
                {loading ? "..." : health?.databaseName || "mergeconflict_lab"}
              </span>
            </div>
          </div>

          {health?.timestamp && (
            <p className="timestamp">
              Last checked: <span className="mono">{health.timestamp}</span>
            </p>
          )}
        </section>

        <section className="card">
          <h2>Phase 1 Scope Checklist</h2>
          <ul className="scope-list">
            <li>Spring Boot 4.0.x REST backend running on Java 25 with Maven Wrapper</li>
            <li>MySQL connection configured via environment variables (`DB_USERNAME`, `DB_PASSWORD`)</li>
            <li>`GET /api/health` endpoint verifying backend and `mergeconflict_lab` connectivity</li>
            <li>React + Vite frontend communicating with Spring Boot via Axios (`/api` proxy)</li>
          </ul>
        </section>
      </main>
    </div>
  );
}
