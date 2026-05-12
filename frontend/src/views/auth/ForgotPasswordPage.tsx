import { useState } from "react";
import { Link } from "react-router-dom";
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
import { forgotPassword } from "../../auth/authService";

export default function ForgotPasswordPage() {
  const [email, setEmail]         = useState("");
  const [loading, setLoading]     = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError]         = useState("");

  const emailError = (() => {
    if (!email.trim()) return "Email is required.";
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) return "Enter a valid email address.";
    return "";
  })();

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setError("");

    if (emailError) return;

    try {
      setLoading(true);
      await forgotPassword(email.trim());
      setSubmitted(true);
    } catch {
      setError("Something went wrong. Please try again.");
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
                  <h1 className="h3 mb-1">Forgot Password</h1>
                  <p className="text-body-secondary mb-0">
                    Enter your email and we'll send you a reset link.
                  </p>
                </div>

                {submitted ? (
                  <CAlert color="success" role="alert">
                    If an account with that email exists, a reset link has been sent.
                    Check your inbox.
                  </CAlert>
                ) : (
                  <>
                    {error && (
                      <CAlert color="danger" className="py-2" role="alert">
                        {error}
                      </CAlert>
                    )}

                    <CForm onSubmit={handleSubmit}>
                      <div className="mb-4">
                        <CInputGroup>
                          <CInputGroupText>@</CInputGroupText>
                          <CFormInput
                            autoComplete="email"
                            disabled={loading}
                            name="email"
                            onChange={(e) => setEmail(e.target.value)}
                            placeholder="Your email address"
                            type="email"
                            value={email}
                          />
                        </CInputGroup>
                      </div>

                      <CButton
                        color="primary"
                        className="w-100"
                        type="submit"
                        disabled={loading || Boolean(emailError)}
                      >
                        {loading ? (
                          <>
                            <CSpinner size="sm" className="me-2" />
                            Sending...
                          </>
                        ) : (
                          "Send Reset Link"
                        )}
                      </CButton>
                    </CForm>
                  </>
                )}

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
