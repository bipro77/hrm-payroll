import { useMemo, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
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
import { isAxiosError } from "axios";
import { getApiErrorMessage } from "../../api/errors";
import Logo from "../../components/Logo";
import { login } from "../../auth/authService";
import { DEMO_ACCOUNTS, demoPassword, isDemoMode } from "../../auth/demo";
import { cilCalendar, cilClock, cilDescription, cilLockLocked, cilShieldAlt, cilUser } from "@coreui/icons";
import CIcon from "@coreui/icons-react";

interface LocationState {
  from?: { pathname?: string };
  message?: string;
}

const FEATURES = [
  [cilClock, "Attendance with automatic absence marking"],
  [cilCalendar, "Leave requests and balances"],
  [cilDescription, "Payslips as PDF"],
  [cilShieldAlt, "Role-based access and audit trail"],
] as const;

const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const locationState = location.state as LocationState | null;

  const redirectTo = locationState?.from?.pathname || "/dashboard";

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [validated, setValidated] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const usernameError = useMemo(() => {
    const value = username.trim();

    if (!value) {
      return "Username or email is required.";
    }

    if (value.includes("@") && !emailPattern.test(value)) {
      return "Enter a valid email address.";
    }

    return "";
  }, [username]);

  const passwordError = useMemo(() => {
    if (!password) {
      return "Password is required.";
    }

    if (password.length < 3) {
      return "Password is too short.";
    }

    return "";
  }, [password]);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setValidated(true);
    setError("");

    if (usernameError || passwordError) {
      return;
    }

    await signIn(username.trim(), password);
  };

  const signIn = async (name: string, secret: string) => {
    setError("");

    try {
      setLoading(true);
      await login({
        username: name,
        password: secret,
      });
      navigate(redirectTo, { replace: true });
    } catch (err) {
      const timedOut = isAxiosError(err) && err.code === "ECONNABORTED";
      setError(
        timedOut
          ? "The server took too long to respond."
          : getApiErrorMessage(err, "Unable to sign in right now.")
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-vh-100 d-flex align-items-center bg-body-tertiary py-4">
      <CContainer style={{ maxWidth: 920 }}>
        <CCard className="border-0 shadow-sm overflow-hidden mx-auto">
          <CRow className="g-0">
            <CCol lg={6} className="brand-panel d-none d-lg-flex flex-column justify-content-center p-5">
              <div className="d-flex align-items-center gap-2 fs-3 fw-semibold mb-4">
                <Logo size={40} inverse />
                PayCore
              </div>
              <p className="fs-5 mb-4">People, attendance and pay in one place.</p>
              <ul className="list-unstyled mb-0">
                {FEATURES.map(([icon, text]) => (
                  <li key={text} className="d-flex align-items-center gap-3 mb-3">
                    <CIcon icon={icon} />
                    {text}
                  </li>
                ))}
              </ul>
            </CCol>
            <CCol lg={6}>
              <CCardBody className="p-4 p-lg-5 mx-auto" style={{ maxWidth: 440 }}>
                <div className="d-flex d-lg-none align-items-center gap-2 fs-4 fw-semibold mb-3">
                  <Logo size={32} />
                  PayCore
                </div>
                <h1 className="h4 mb-4">Sign in</h1>

                {locationState?.message && (
                  <CAlert color="success" className="py-2" role="alert">
                    {locationState.message}
                  </CAlert>
                )}

                {error && (
                  <CAlert color="danger" className="py-2" role="alert">
                    {error}
                  </CAlert>
                )}

                <CForm noValidate validated={validated} onSubmit={handleSubmit}>
                  <div className="mb-3">
                    <CInputGroup>
                      <CInputGroupText>
                        <CIcon icon={cilUser} />
                      </CInputGroupText>
                      <CFormInput
                        autoComplete="username"
                        disabled={loading}
                        feedbackInvalid={usernameError}
                        invalid={validated && Boolean(usernameError)}
                        name="username"
                        onChange={(event) => setUsername(event.target.value)}
                        placeholder="Username or email"
                        required
                        value={username}
                      />
                    </CInputGroup>
                  </div>

                  <div className="mb-4">
                    <CInputGroup>
                      <CInputGroupText>
                        <CIcon icon={cilLockLocked} />
                      </CInputGroupText>
                      <CFormInput
                        autoComplete="current-password"
                        disabled={loading}
                        feedbackInvalid={passwordError}
                        invalid={validated && Boolean(passwordError)}
                        name="password"
                        onChange={(event) => setPassword(event.target.value)}
                        placeholder="Password"
                        required
                        type={showPassword ? "text" : "password"}
                        value={password}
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
                  </div>

                  <CButton color="primary" className="w-100" type="submit" disabled={loading}>
                    {loading ? (
                      <>
                        <CSpinner size="sm" className="me-2" />
                        Signing in
                      </>
                    ) : (
                      "Sign in"
                    )}
                  </CButton>

                  {isDemoMode() && (
                    <div className="text-center small text-body-secondary mt-3">
                      <div>Portfolio demo with fictional data. Do not enter a real password.</div>
                      <div className="mt-2">Explore the live demo</div>
                    </div>
                  )}
                  {isDemoMode() && (
                    <div className="d-flex gap-2 mt-2">
                      {DEMO_ACCOUNTS.map((account) => (
                        <CButton
                          key={account.username}
                          color="primary"
                          variant="outline"
                          className="flex-fill"
                          type="button"
                          disabled={loading}
                          onClick={() => signIn(account.username, demoPassword())}
                        >
                          {account.label}
                        </CButton>
                      ))}
                    </div>
                  )}

                  <div className="mt-3 text-center">
                    <Link to="/forgot-password" className="text-decoration-none small text-body-secondary">
                      Forgot password?
                    </Link>
                  </div>
                  <div className="mt-3 pt-3 border-top text-center small text-body-secondary">
                    <div>Spring Boot · React · PostgreSQL · Redis · Docker</div>
                    <div className="mt-1">
                      Built by Biprojit Mondal · <Link to="/about">About this project</Link>
                    </div>
                  </div>
                </CForm>
              </CCardBody>
            </CCol>
          </CRow>
        </CCard>
      </CContainer>
    </div>
  );
}
