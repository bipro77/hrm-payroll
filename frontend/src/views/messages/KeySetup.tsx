import { useState, type FormEvent } from "react";
import { CAlert, CButton, CCard, CCardBody, CFormInput, CFormCheck } from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { useMessaging } from "../../messaging/context";

/**
 * Normally never seen: signing in opens the keys by itself. It appears only when the sign-in
 * password is not at hand (a page reload in a browser that lost its key) or no longer fits
 * (the password was reset by an administrator or through "forgot password").
 */
export default function KeySetup() {
  const { status, setUp, unlock, autoError } = useMessaging();
  const [password, setPassword] = useState("");
  const [understood, setUnderstood] = useState(false);
  const [resetting, setResetting] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const creating = status === "setup" || resetting;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await (creating ? setUp(password) : unlock(password));
    } catch (err) {
      setError(getApiErrorMessage(err, err instanceof Error ? err.message : "Something went wrong"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <CCard className="mx-auto" style={{ maxWidth: "30rem" }}>
      <CCardBody>
        <h2 className="h5">{creating ? "Turn on secure messaging" : "Open your messages"}</h2>
        <p className="text-body-secondary">
          Messages and calls are end-to-end encrypted. Enter your current sign-in password to{" "}
          {creating ? "create your keys." : "read them on this browser."}
        </p>
        {resetting && (
          <CAlert color="warning" className="small">
            Starting again means your earlier messages can no longer be read.
          </CAlert>
        )}
        {autoError && !error && !resetting && (
          <CAlert color="warning" className="small">
            Your keys could not be opened automatically when you signed in: {autoError}
          </CAlert>
        )}
        {error && <CAlert color="danger">{error}</CAlert>}
        <form onSubmit={submit}>
          <CFormInput
            type="password" label="Sign-in password" className="mb-3" required
            autoComplete="current-password"
            value={password} onChange={(e) => setPassword(e.target.value)}
          />
          {resetting && (
            <CFormCheck
              id="understood" className="mb-3" label="I understand my earlier messages will be lost"
              checked={understood} onChange={(e) => setUnderstood(e.target.checked)}
            />
          )}
          <CButton type="submit" color="primary" disabled={busy || (resetting && !understood)}>
            {busy ? "Please wait…" : creating ? "Create keys" : "Open"}
          </CButton>
          {!creating && (
            <CButton color="link" type="button" onClick={() => { setResetting(true); setPassword(""); }}>
              My password was reset
            </CButton>
          )}
        </form>
      </CCardBody>
    </CCard>
  );
}
