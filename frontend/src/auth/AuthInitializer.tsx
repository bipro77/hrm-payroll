import { useEffect, useState } from "react";
import { CSpinner } from "@coreui/react";
import { getAccessToken, getAuthSession, clearAuthSession } from "./authStorage";
import { refreshAccessToken } from "./authService";

interface Props {
  children: React.ReactNode;
}

/**
 * Runs once on app start before any route is rendered.
 *
 * Problem it solves:
 *   The access token lives only in memory (never localStorage).
 *   On a page refresh that memory is lost, so isAuthenticated() returns
 *   false and ProtectedRoute sends the user to /login — even though the
 *   HttpOnly refresh-token cookie is still valid.
 *
 * Fix:
 *   If the session metadata in localStorage says the user was logged in,
 *   attempt a silent token refresh via the cookie before rendering anything.
 *   On success the new access token is stored in memory and the app renders
 *   normally. On failure the stale session is cleared and ProtectedRoute
 *   redirects to /login as expected.
 */
export default function AuthInitializer({ children }: Props) {
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const init = async () => {
      // Token already in memory (same tab, no refresh needed)
      if (getAccessToken()) {
        setReady(true);
        return;
      }

      // Session metadata exists — user was logged in before the refresh
      if (getAuthSession()) {
        try {
          await refreshAccessToken();
        } catch {
          // Cookie expired or revoked — clear the stale session metadata
          clearAuthSession();
        }
      }

      setReady(true);
    };

    init();
  }, []);

  if (!ready) {
    return (
      <div
        className="min-vh-100 d-flex align-items-center justify-content-center"
        aria-label="Loading"
      >
        <CSpinner color="primary" />
      </div>
    );
  }

  return <>{children}</>;
}
