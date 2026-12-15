import { useEffect, useState } from "react";
import ConflictDetectionPage from "./pages/ConflictDetectionPage";
import HomePage from "./pages/HomePage";
import RepositoryManagerPage from "./pages/RepositoryManagerPage";
import { fetchHealthStatus } from "./services/api";

export default function App() {
  const [activePage, setActivePage] = useState("repositories");
  const [selectedConflictRepoId, setSelectedConflictRepoId] = useState(null);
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

  const handleOpenConflictDetection = (repositoryId = null) => {
    setSelectedConflictRepoId(repositoryId);
    setActivePage("conflicts");
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">MC</div>
          <div>
            <div className="brand-title">MergeConflict Lab</div>
            <div className="brand-subtitle">Phase 3: Conflict Detection</div>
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
            className={`nav-button ${activePage === "conflicts" ? "nav-item-active" : ""}`}
            onClick={() => handleOpenConflictDetection(null)}
          >
            Conflict Detection
          </button>
          <button
            type="button"
            className={`nav-button ${activePage === "overview" ? "nav-item-active" : ""}`}
            onClick={() => setActivePage("overview")}
          >
            System Overview
          </button>

          <div className="nav-label">Upcoming Phases</div>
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
        {activePage === "repositories" && (
          <RepositoryManagerPage onDetectConflicts={handleOpenConflictDetection} />
        )}
        {activePage === "conflicts" && (
          <ConflictDetectionPage
            initialRepositoryId={selectedConflictRepoId}
            onNavigateToRepositories={() => setActivePage("repositories")}
          />
        )}
        {activePage === "overview" && <HomePage />}
      </main>
    </div>
  );
}
