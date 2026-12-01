import { isAxiosError } from "axios";

const SERVER_UNAVAILABLE_MESSAGE =
  "Cannot reach the server. Check your connection and try again in a moment.";

// Gateway statuses returned by the reverse proxy while the backend is down or restarting.
const GATEWAY_STATUSES = new Set([502, 503, 504]);

/**
 * Reads the human-readable message the backend puts in its error body
 * ({ status, error, message }). When the server cannot be reached at all (no
 * response, or a gateway error from the proxy), says so instead of showing a
 * page-specific message that would hide the real cause. Otherwise falls back to
 * the page-specific message.
 */
export function getApiErrorMessage(err: unknown, fallback: string): string {
  if (isAxiosError(err)) {
    const message = err.response?.data?.message;
    if (typeof message === "string" && message.trim()) {
      return message;
    }
    if (!err.response || GATEWAY_STATUSES.has(err.response.status)) {
      return SERVER_UNAVAILABLE_MESSAGE;
    }
  }
  return fallback;
}
