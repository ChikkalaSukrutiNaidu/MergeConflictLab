import { useEffect, useState } from "react";
import HomePage from "./pages/HomePage";
import RepositoryManagerPage from "./pages/RepositoryManagerPage";
import { fetchHealthStatus } from "./services/api";

export default function App() {
  const [activePage, setActivePage] = useState("repositories");
  const [healthStatus, setHealthStatus] = useState("CHECKING");

  useEffect(() => {
    let active = true;
    fetchHealthStatus()
      .then((data) => {
        if (!active) return;
        setHealthStatus(data?.status === "UP" ? "UP" : "DEGRADED");
      })
      .catch(() => {
        if (!active) return;
        setHealthStatus("OFFLINE");
      });
    return () => {
      active = false;
    };
  }, [activePage]);

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">MC</div>
          <div>
            <div className="brand-title">MergeConflict Lab</div>
            <div className="brand-subtitle">Phase 2: Repository Manager</div>
          </div>
        </div>

        <nav className="nav-section" aria-label="Primary navigation">
          <div className="nav-label">Workspace</div>
          <button
            type="button"
            className={`nav-button ${activePage === "repositories" ? "nav-item-active" : ""}`}
            onClick={() => setActivePage("repositories")}
          >
            Repository Manager
          </button>
          <button
            type="button"
            className={`nav-button ${activePage === "overview" ? "nav-item-active" : ""}`}
            onClick={() => setActivePage("overview")}
          >
            System Overview
          </button>

          <div className="nav-label">Upcoming Phases</div>
          <div className="nav-item nav-item-muted">Conflict Workspace (Phase 3)</div>
          <div className="nav-item nav-item-muted">Resolution Editor (Phase 4)</div>
          <div className="nav-item nav-item-muted">AI Assistant (Phase 5)</div>
          <div className="nav-item nav-item-muted">Validation &amp; History (Phase 6)</div>
        </nav>

        <div className="sidebar-footer">
          <span className="status-label">Backend Health</span>
          <span
            className={`badge ${
              healthStatus === "UP"
                ? "badge-success"
                : healthStatus === "CHECKING"
                ? "badge-neutral"
                : "badge-warning"
            }`}
          >
            {healthStatus}
          </span>
        </div>
      </aside>

      <main className="main-content">
        {activePage === "repositories" ? <RepositoryManagerPage /> : <HomePage />}
      </main>
    </div>
  );
}
