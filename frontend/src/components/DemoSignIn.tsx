import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { CAlert, CButton, CSpinner } from "@coreui/react";
import { getApiErrorMessage } from "../api/errors";
import { login } from "../auth/authService";
import { DEMO_ACCOUNTS, demoPassword, isDemoMode } from "../auth/demo";

/**
 * One-click entry for visitors: sign in as the read-only HR or employee demo account.
 * On a build without demo mode it offers the normal sign-in page instead.
 */
export default function DemoSignIn({ className = "" }: { className?: string }) {
  const navigate = useNavigate();
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");

  if (!isDemoMode()) {
    return (
      <div className={className}>
        <CButton color="primary" size="lg" as={Link} to="/login">
          Sign in
        </CButton>
      </div>
    );
  }

  const signIn = async (username: string) => {
    setBusy(username);
    setError("");
    try {
      await login({ username, password: demoPassword() });
      navigate("/dashboard", { replace: true });
    } catch (err) {
      setError(getApiErrorMessage(err, "The demo could not start. Please try again."));
      setBusy("");
    }
  };

  return (
    <div className={className}>
      <div className="d-flex flex-wrap gap-2">
        {DEMO_ACCOUNTS.map((account, index) => (
          <CButton
            key={account.username}
            size="lg"
            color="primary"
            variant={index === 0 ? undefined : "outline"}
            disabled={busy !== ""}
            onClick={() => signIn(account.username)}
          >
            {busy === account.username && <CSpinner size="sm" className="me-2" />}
            {account.label}
          </CButton>
        ))}
      </div>
      {error && (
        <CAlert color="danger" className="py-2 mt-3 mb-0" role="alert">
          {error}
        </CAlert>
      )}
    </div>
  );
}
