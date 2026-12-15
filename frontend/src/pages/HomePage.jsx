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
    <>
      <header className="page-header">
        <div>
          <h1>System Overview</h1>
          <p className="subtitle">
            Backend API and MySQL database connectivity status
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
        <h2>Platform Capabilities</h2>
        <ul className="scope-list">
          <li>Spring Boot 4.0.10 REST backend running on Java 25 with Maven Wrapper</li>
          <li>MySQL connection configured via environment variables (`DB_USERNAME`, `DB_PASSWORD`)</li>
          <li>`GET /api/health` endpoint verifying backend and `mergeconflict_lab` connectivity</li>
          <li>Phase 2 Repository Manager using safe, read-only Git CLI inspection via ProcessBuilder</li>
        </ul>
      </section>
    </>
  );
}
