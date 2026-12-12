import axios from "axios";

const apiClient = axios.create({
  baseURL: "/api",
  timeout: 5000,
  headers: {
    "Content-Type": "application/json",
  },
});

/**
 * Calls GET /api/health on the Spring Boot backend.
 * Returns structured health data even when HTTP 503 is returned (DB down),
 * or throws an error if the backend server itself is unreachable.
 */
export async function fetchHealthStatus() {
  try {
    const response = await apiClient.get("/health");
    return response.data;
  } catch (error) {
    if (error.response && error.response.data) {
      return error.response.data;
    }
    throw new Error(
      "Cannot reach Spring Boot backend at /api/health. Make sure the backend is running on port 8080."
    );
  }
}

export default apiClient;
