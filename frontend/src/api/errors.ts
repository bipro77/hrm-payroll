import { isAxiosError } from "axios";

/**
 * Reads the human-readable message the backend puts in its error body
 * ({ status, error, message }). Falls back to a page-specific message when the
 * request never reached the server or the body has no message.
 */
export function getApiErrorMessage(err: unknown, fallback: string): string {
  if (isAxiosError(err)) {
    const message = err.response?.data?.message;
    if (typeof message === "string" && message.trim()) {
      return message;
    }
  }
  return fallback;
}
