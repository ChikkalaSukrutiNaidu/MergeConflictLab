
import axios from "axios";

const apiClient = axios.create({
  baseURL: "/api",
  timeout: 10000,
  headers: {
    "Content-Type": "application/json",
  },
});

function extractErrorMessage(error, fallbackMessage) {
  if (error.response?.data?.message) {
    return error.response.data.message;
  }

  if (error.response?.data?.error) {
    return error.response.data.error;
  }

  if (error.code === "ECONNABORTED") {
    return "Request timed out while waiting for the backend.";
  }

  return fallbackMessage;
}

export async function fetchHealthStatus() {
  try {
    const response = await apiClient.get("/health");
    return response.data;
  } catch (error) {
    if (error.response && error.response.data) {
      return error.response.data;
    }

    throw new Error(
      "Cannot reach Spring Boot backend at /api/health. Make sure the backend is running."
    );
  }
}

export async function fetchRepositories() {
  try {
    const response = await apiClient.get("/repositories");
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load registered repositories.")
    );
  }
}

export async function fetchRepositoryDetails(id) {
  try {
    const response = await apiClient.get(`/repositories/${id}`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load repository details.")
    );
  }
}

export async function registerRepository(payload) {
  try {
    const response = await apiClient.post("/repositories", payload);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to register repository.")
    );
  }
}

export async function refreshRepository(id) {
  try {
    const response = await apiClient.post(`/repositories/${id}/refresh`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to refresh repository.")
    );
  }
}

export async function deleteRepository(id) {
  try {
    const response = await apiClient.delete(`/repositories/${id}`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to remove repository registration.")
    );
  }
}

export async function detectConflicts(payload) {
  try {
    const response = await apiClient.post("/conflicts/detect", payload, {
      timeout: 45000,
    });
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to run conflict detection.")
    );
  }
}

export async function fetchConflictSessions(repositoryId = null) {
  try {
    const config = repositoryId ? { params: { repositoryId } } : undefined;
    const response = await apiClient.get("/conflicts", config);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load conflict detection sessions.")
    );
  }
}

export async function fetchConflictSession(sessionId) {
  try {
    const response = await apiClient.get(`/conflicts/${sessionId}`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load conflict session details.")
    );
  }
}

export async function fetchConflictSessionFiles(sessionId) {
  try {
    const response = await apiClient.get(`/conflicts/${sessionId}/files`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load conflicted files.")
    );
  }
}

export async function deleteConflictSession(sessionId) {
  try {
    const response = await apiClient.delete(`/conflicts/${sessionId}`);
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to delete conflict session.")
    );
  }
}

// Phase 4: Fetch Base, Target, Source and Working file content.
export async function fetchConflictFileContent(sessionId, fileId) {
  try {
    const response = await apiClient.get(
      `/conflicts/${sessionId}/files/${fileId}/content`,
      { timeout: 15000 }
    );
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to load conflict file content.")
    );
  }
}

// Phase 4: Save resolved content and stage the file in the isolated workspace.
export async function resolveConflictFile(sessionId, fileId, resolvedContent) {
  try {
    const response = await apiClient.put(
      `/conflicts/${sessionId}/files/${fileId}/resolve`,
      { resolvedContent },
      { timeout: 15000 }
    );
    return response.data;
  } catch (error) {
    throw new Error(
      extractErrorMessage(error, "Failed to resolve conflict.")
    );
  }
}

export default apiClient;
