import { useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  CAlert,
  CButton,
  CCard,
  CCardBody,
  CCol,
  CContainer,
  CForm,
  CFormInput,
  CInputGroup,
  CInputGroupText,
  CRow,
  CSpinner,
} from "@coreui/react";
import { changePassword, logout } from "../../auth/authService";
import { getAuthSession } from "../../auth/authStorage";

// Must match the backend @Pattern in ChangePasswordRequest
const passwordPattern = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).+$/;

export default function ChangePasswordPage() {
  const navigate = useNavigate();
  const mustChange = getAuthSession()?.mustChangePassword === true;

  const [currentPassword, setCurrentPassword]   = useState("");
  const [newPassword, setNewPassword]           = useState("");
  const [confirmPassword, setConfirmPassword]   = useState("");
  const [showCurrent, setShowCurrent]           = useState(false);
  const [showNew, setShowNew]                   = useState(false);
  const [showConfirm, setShowConfirm]           = useState(false);
  const [loading, setLoading]                   = useState(false);
  const [error, setError]                       = useState("");
  const [success, setSuccess]                   = useState("");

  const mismatch = confirmPassword.length > 0 && newPassword !== confirmPassword;
  const sameAsCurrent =
    newPassword.length > 0 && currentPassword.length > 0 && newPassword === currentPassword;
  const weakPassword =
    newPassword.length > 0 && (newPassword.length < 8 || !passwordPattern.test(newPassword));

  const strengthScore = newPassword.length === 0 ? 0 : [
    newPassword.length >= 8,
    /[a-z]/.test(newPassword),
    /[A-Z]/.test(newPassword),
    /\d/.test(newPassword),
    /[^A-Za-z0-9]/.test(newPassword),
  ].filter(Boolean).length;
  const strengthLabel = ["", "Weak", "Weak", "Fair", "Good", "Strong"][strengthScore];
  const strengthColor = ["", "danger", "danger", "warning", "info", "success"][strengthScore];

  const isValid =
    currentPassword.trim().length > 0 &&
    newPassword.length >= 8 &&
    passwordPattern.test(newPassword) &&
    newPassword === confirmPassword &&
    !sameAsCurrent;

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setError("");
    setSuccess("");

    if (!isValid) return;

    try {
      setLoading(true);
      // Messages are locked with the password, so lock them with the new one before it changes
      // (afterwards every session is signed out). Undone if the change is refused.
      const { carryKeysToNewPassword } = await import("../../messaging/session");
      const undoKeys = await carryKeysToNewPassword(currentPassword, newPassword);
      try {
        await changePassword(currentPassword, newPassword, confirmPassword);
      } catch (failure) {
        await undoKeys?.().catch(() => {});
        throw failure;
      }
      setSuccess("Password changed. You will be logged out in a moment…");

      // Give the user a second to read the message, then log out
      setTimeout(async () => {
        await logout();
        navigate("/login", { replace: true, state: { message: "Password changed. Please sign in again." } });
      }, 1500);
    } catch (err: unknown) {
      const msg =
        (err as { response?: { data?: { message?: string } } })?.response?.data?.message ??
        "Something went wrong. Please try again.";
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <CContainer className="py-4">
      <CRow className="justify-content-center">
        <CCol xs={12} sm={10} md={7} lg={5} xl={4}>
          <CCard className="border-0 shadow-sm">
            <CCardBody className="p-4">
              <div className="mb-4">
                <h1 className="h3 mb-1">Change Password</h1>
                <p className="text-body-secondary mb-0">
                  All active sessions will be signed out after the change.
                </p>
              </div>

              {mustChange && (
                <CAlert color="warning" className="py-2" role="status">
                  Your account has a temporary password. Choose your own to continue. Your current
                  password is the temporary one you were given.
                </CAlert>
              )}

              {error && (
                <CAlert color="danger" className="py-2" role="alert">
                  {error}
                </CAlert>
              )}

              {success && (
                <CAlert color="success" className="py-2" role="alert">
                  {success}
                </CAlert>
              )}

              <CForm onSubmit={handleSubmit}>
                {/* Current password */}
                <div className="mb-3">
                  <label className="form-label small fw-semibold">Current Password</label>
                  <CInputGroup>
                    <CFormInput
                      autoComplete="current-password"
                      disabled={loading}
                      onChange={(e) => setCurrentPassword(e.target.value)}
                      placeholder="Current password"
                      type={showCurrent ? "text" : "password"}
                      value={currentPassword}
                    />
                    <CInputGroupText
                      role="button"
                      title={showCurrent ? "Hide" : "Show"}
                      onClick={() => setShowCurrent((v) => !v)}
                      style={{ cursor: "pointer" }}
                    >
                      {showCurrent ? "Hide" : "Show"}
                    </CInputGroupText>
                  </CInputGroup>
                </div>

                {/* New password */}
                <div className="mb-3">
                  <label className="form-label small fw-semibold">New Password</label>
                  <CInputGroup>
                    <CFormInput
                      autoComplete="new-password"
                      disabled={loading}
                      invalid={sameAsCurrent || weakPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      placeholder="New password"
                      type={showNew ? "text" : "password"}
                      value={newPassword}
                    />
                    <CInputGroupText
                      role="button"
                      title={showNew ? "Hide" : "Show"}
                      onClick={() => setShowNew((v) => !v)}
                      style={{ cursor: "pointer" }}
                    >
                      {showNew ? "Hide" : "Show"}
                    </CInputGroupText>
                  </CInputGroup>
                  {weakPassword && (
                    <div className="invalid-feedback d-block">
                      Must include uppercase, lowercase, number, and special character.
                    </div>
                  )}
                  {sameAsCurrent && (
                    <div className="invalid-feedback d-block">
                      New password must differ from the current password.
                    </div>
                  )}
                  {newPassword.length > 0 && (
                    <div className="mt-2">
                      <div className="d-flex gap-1 mb-1">
                        {[1, 2, 3, 4, 5].map((i) => (
                          <div
                            key={i}
                            className={`flex-fill rounded ${strengthScore >= i ? `bg-${strengthColor}` : "bg-secondary-subtle"}`}
                            style={{ height: 4 }}
                          />
                        ))}
                      </div>
                      <small className={`text-${strengthColor}`}>{strengthLabel}</small>
                    </div>
                  )}
                  {!newPassword && (
                    <small className="text-body-secondary d-block mt-1">
                      Min 8 characters with uppercase, lowercase, number, and special character.
                    </small>
                  )}
                </div>

                {/* Confirm new password */}
                <div className="mb-4">
                  <label className="form-label small fw-semibold">Confirm New Password</label>
                  <CInputGroup>
                    <CFormInput
                      autoComplete="new-password"
                      disabled={loading}
                      invalid={mismatch}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      placeholder="Repeat new password"
                      type={showConfirm ? "text" : "password"}
                      value={confirmPassword}
                    />
                    <CInputGroupText
                      role="button"
                      title={showConfirm ? "Hide" : "Show"}
                      onClick={() => setShowConfirm((v) => !v)}
                      style={{ cursor: "pointer" }}
                    >
                      {showConfirm ? "Hide" : "Show"}
                    </CInputGroupText>
                  </CInputGroup>
                  {mismatch && (
                    <div className="invalid-feedback d-block">Passwords do not match.</div>
                  )}
                </div>

                <CButton
                  color="primary"
                  className="w-100"
                  disabled={!isValid || loading}
                  type="submit"
                >
                  {loading ? (
                    <>
                      <CSpinner size="sm" className="me-2" />
                      Saving…
                    </>
                  ) : (
                    "Change Password"
                  )}
                </CButton>
              </CForm>
            </CCardBody>
          </CCard>
        </CCol>
      </CRow>
    </CContainer>
  );
}
