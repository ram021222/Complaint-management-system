import axios from "axios";

const DEFAULT_PRODUCTION_API_BASE_URL = "https://complaint-management-system-yh8c.onrender.com";
const apiBaseUrl = import.meta.env.VITE_API_BASE_URL
  || (import.meta.env.PROD ? DEFAULT_PRODUCTION_API_BASE_URL : "");

const api = axios.create({
  baseURL: apiBaseUrl.replace(/\/$/, "")
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem("cms_token");
  const isPublicAuthRequest = config.url === "/api/auth/login"
    || config.url === "/api/auth/register";
  if (token && !isPublicAuthRequest) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 && localStorage.getItem("cms_token")) {
      localStorage.removeItem("cms_token");
      localStorage.removeItem("cms_user");
      window.dispatchEvent(new Event("cms-session-expired"));
    }

    const message = error.response?.data?.message
      || error.response?.data?.detail
      || error.message
      || "Request failed";
    const requestError = new Error(message);
    requestError.status = error.response?.status;
    return Promise.reject(requestError);
  }
);

export default api;
