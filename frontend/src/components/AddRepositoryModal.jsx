import { useState } from "react";

export default function AddRepositoryModal({ isOpen, onClose, onRegister }) {
  const [name, setName] = useState("");
  const [localPath, setLocalPath] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [validationError, setValidationError] = useState("");

  if (!isOpen) {
    return null;
  }

  const handleClose = () => {
    if (submitting) {
      return;
    }
    setValidationError("");
    onClose();
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const trimmedName = name.trim();
    const trimmedPath = localPath.trim();

    if (!trimmedName) {
      setValidationError("Repository name is required.");
      return;
    }
    if (!trimmedPath) {
      setValidationError("Absolute local folder path is required.");
      return;
    }

    setValidationError("");
    setSubmitting(true);
    try {
      await onRegister({ name: trimmedName, localPath: trimmedPath });
      setName("");
      setLocalPath("");
      onClose();
    } catch (err) {
      setValidationError(err.message || "Unable to register repository.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="add-repo-title">
      <div className="modal-panel">
        <div className="modal-header">
          <div>
            <h2 id="add-repo-title">Add Local Git Repository</h2>
            <p className="modal-subtitle">
              Register an existing local Git repository in read-only mode.
            </p>
          </div>
          <button
            type="button"
            className="btn-icon"
            onClick={handleClose}
            disabled={submitting}
            aria-label="Close modal"
          >
            ✕
          </button>
        </div>

        <form onSubmit={handleSubmit} className="modal-form">
          {validationError && (
            <div className="alert alert-error" role="alert">
              {validationError}
            </div>
          )}

          <div className="form-group">
            <label htmlFor="repo-name">Repository Name</label>
            <input
              id="repo-name"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g., My Java Project"
              maxLength={150}
              disabled={submitting}
              autoFocus
            />
          </div>

          <div className="form-group">
            <label htmlFor="repo-path">Absolute Local Folder Path</label>
            <input
              id="repo-path"
              type="text"
              className="mono"
              value={localPath}
              onChange={(e) => setLocalPath(e.target.value)}
              placeholder="e.g., C:\Users\sama\Documents\MyJavaProject"
              disabled={submitting}
            />
            <span className="field-hint">
              Must point to the root folder of an existing Git repository. Nothing on disk will be modified.
            </span>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              className="btn-secondary"
              onClick={handleClose}
              disabled={submitting}
            >
              Cancel
            </button>
            <button type="submit" className="btn-primary" disabled={submitting}>
              {submitting ? "Validating & Registering..." : "Register Repository"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
