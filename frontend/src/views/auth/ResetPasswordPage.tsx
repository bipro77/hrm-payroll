import { useMemo, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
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
import { getApiErrorMessage } from "../../api/errors";
import { resetPassword } from "../../auth/authService";

const passwordPattern = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).+$/;

export default function ResetPasswordPage() {
  const [searchParams]  = useSearchParams();
  const navigate        = useNavigate();
  const token           = searchParams.get("token") ?? "";
  // Set by the link in an account invitation email (a new employee choosing a first password).
  const invited         = searchParams.get("invited") === "1";

  const [newPassword, setNewPassword]         = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword]       = useState(false);
  const [showConfirm, setShowConfirm]         = useState(false);
  const [validated, setValidated]             = useState(false);
  const [loading, setLoading]                 = useState(false);
  const [error, setError]                     = useState("");

  const passwordError = useMemo(() => {
    if (!newPassword) return "Password is required.";
    if (newPassword.length < 8) return "Password must be at least 8 characters.";
    if (!passwordPattern.test(newPassword))
      return "Must include uppercase, lowercase, number, and special character.";
    return "";
  }, [newPassword]);

  const strengthScore = newPassword.length === 0 ? 0 : [
    newPassword.length >= 8,
    /[a-z]/.test(newPassword),
    /[A-Z]/.test(newPassword),
    /\d/.test(newPassword),
    /[^A-Za-z0-9]/.test(newPassword),
  ].filter(Boolean).length;
  const strengthLabel = ["", "Weak", "Weak", "Fair", "Good", "Strong"][strengthScore];
  const strengthColor = ["", "danger", "danger", "warning", "info", "success"][strengthScore];

  const confirmError = useMemo(() => {
    if (!confirmPassword) return "Please confirm your password.";
    if (confirmPassword !== newPassword) return "Passwords do not match.";
    return "";
  }, [confirmPassword, newPassword]);

  if (!token) {
    return (
      <div className="min-vh-100 d-flex align-items-center bg-body-tertiary py-4">
        <CContainer>
          <CRow className="justify-content-center">
            <CCol xs={12} sm={10} md={7} lg={5} xl={4}>
              <CCard className="border-0 shadow-sm">
                <CCardBody className="p-4 text-center">
                  <CAlert color="danger" role="alert">
                    Invalid or missing reset token.
                  </CAlert>
                  <Link to="/forgot-password" className="text-decoration-none small">
                    Request a new reset link
                  </Link>
                </CCardBody>
              </CCard>
            </CCol>
          </CRow>
        </CContainer>
      </div>
    );
  }

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setValidated(true);
    setError("");

    if (passwordError || confirmError) return;

    try {
      setLoading(true);
      await resetPassword(token, newPassword);
      navigate("/login", {
        state: { message: invited
            ? "Password set. Sign in with your email address and the new password."
            : "Password reset successfully. Please sign in." },
      });
    } catch (err) {
      setError(
        getApiErrorMessage(err, "Failed to reset password. The link may have expired.")
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-vh-100 d-flex align-items-center bg-body-tertiary py-4">
      <CContainer>
        <CRow className="justify-content-center">
          <CCol xs={12} sm={10} md={7} lg={5} xl={4}>
            <CCard className="border-0 shadow-sm">
              <CCardBody className="p-4">
                <div className="mb-4">
                  <h1 className="h3 mb-1">{invited ? "Welcome to HRM Payroll" : "Reset Password"}</h1>
                  <p className="text-body-secondary mb-0">
                    {invited
                      ? "Choose a password to finish setting up your account."
                      : "Choose a new password."}
                  </p>
                </div>

                {error && (
                  <CAlert color="danger" className="py-2" role="alert">
                    {error}{" "}
                    <Link to="/forgot-password" className="alert-link">
                      Request a new link
                    </Link>
                  </CAlert>
                )}

                <CForm noValidate validated={validated} onSubmit={handleSubmit}>
                  <div className="mb-3">
                    <CInputGroup>
                      <CInputGroupText>*</CInputGroupText>
                      <CFormInput
                        autoComplete="new-password"
                        disabled={loading}
                        feedbackInvalid={passwordError}
                        invalid={validated && Boolean(passwordError)}
                        name="newPassword"
                        onChange={(e) => setNewPassword(e.target.value)}
                        placeholder="New password"
                        required
                        type={showPassword ? "text" : "password"}
                        value={newPassword}
                      />
                      <CInputGroupText
                        role="button"
                        style={{ cursor: "pointer", userSelect: "none" }}
                        onClick={() => setShowPassword((v) => !v)}
                        title={showPassword ? "Hide password" : "Show password"}
                      >
                        {showPassword ? "Hide" : "Show"}
                      </CInputGroupText>
                    </CInputGroup>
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

                  <div className="mb-4">
                    <CInputGroup>
                      <CInputGroupText>*</CInputGroupText>
                      <CFormInput
                        autoComplete="new-password"
                        disabled={loading}
                        feedbackInvalid={confirmError}
                        invalid={validated && Boolean(confirmError)}
                        name="confirmPassword"
                        onChange={(e) => setConfirmPassword(e.target.value)}
                        placeholder="Confirm new password"
                        required
                        type={showConfirm ? "text" : "password"}
                        value={confirmPassword}
                      />
                      <CInputGroupText
                        role="button"
                        style={{ cursor: "pointer", userSelect: "none" }}
                        onClick={() => setShowConfirm((v) => !v)}
                        title={showConfirm ? "Hide password" : "Show password"}
                      >
                        {showConfirm ? "Hide" : "Show"}
                      </CInputGroupText>
                    </CInputGroup>
                  </div>

                  <CButton
                    color="primary"
                    className="w-100"
                    type="submit"
                    disabled={loading}
                  >
                    {loading ? (
                      <>
                        <CSpinner size="sm" className="me-2" />
                        {invited ? "Saving..." : "Resetting..."}
                      </>
                    ) : (
                      invited ? "Set Password" : "Reset Password"
                    )}
                  </CButton>
                </CForm>

                <div className="mt-3 text-center">
                  <Link to="/login" className="text-decoration-none small">
                    ← Back to Sign in
                  </Link>
                </div>
              </CCardBody>
            </CCard>
          </CCol>
        </CRow>
      </CContainer>
    </div>
  );
}
