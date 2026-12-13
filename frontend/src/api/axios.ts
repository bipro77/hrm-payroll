import axios, {
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from "axios";
import { clearAuthSession, getAccessToken } from "../auth/authStorage";

const API = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "/api",
  withCredentials: true,   // sends refreshToken cookie on every request
  timeout: 15000,
});

// ── Request interceptor ──────────────────────────────────────────────────────

API.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getAccessToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// ── Response interceptor — silent token refresh ──────────────────────────────

type QueueEntry = {
  resolve: (value: unknown) => void;
  reject: (reason?: unknown) => void;
};

let isRefreshing = false;
let failedQueue: QueueEntry[] = [];

function processQueue(error: unknown, token: string | null): void {
  failedQueue.forEach(({ resolve, reject }) => {
    if (error) {
      reject(error);
    } else {
      resolve(token);
    }
  });
  failedQueue = [];
}

// Used before anyone is signed in: a 401 here is the answer to the request itself,
// not an expired access token, so there is nothing to refresh.
const PUBLIC_AUTH_PATHS = ["/auth/login", "/auth/forgot-password", "/auth/reset-password"];

API.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config as AxiosRequestConfig & {
      _retry?: boolean;
      _skipRefresh?: boolean;
    };

    const is401 = error.response?.status === 401;
    const alreadyRetried = originalRequest._retry;
    const isRefreshCall = originalRequest._skipRefresh;

    const isPublicAuthCall = PUBLIC_AUTH_PATHS.includes(originalRequest.url ?? "");

    if (!is401 || alreadyRetried || isRefreshCall || isPublicAuthCall) {
      return Promise.reject(error);
    }

    if (isRefreshing) {
      // Queue the request until the refresh resolves
      return new Promise((resolve, reject) => {
        failedQueue.push({
          resolve: (token) => {
            if (originalRequest.headers) {
              (originalRequest.headers as Record<string, string>).Authorization =
                `Bearer ${token}`;
            }
            resolve(API(originalRequest));
          },
          reject,
        });
      });
    }

    originalRequest._retry = true;
    isRefreshing = true;

    try {
      // Dynamic import breaks circular dependency (authService → axios → authService)
      const { refreshAccessToken } = await import("../auth/authService");
      const refreshed = await refreshAccessToken();

      processQueue(null, refreshed.token);

      if (originalRequest.headers) {
        (originalRequest.headers as Record<string, string>).Authorization =
          `Bearer ${refreshed.token}`;
      }

      return API(originalRequest);
    } catch (refreshError) {
      processQueue(refreshError, null);
      clearAuthSession();

      if (window.location.pathname !== "/login") {
        window.location.href = "/login";
      }

      return Promise.reject(refreshError);
    } finally {
      isRefreshing = false;
    }
  }
);

export default API;
