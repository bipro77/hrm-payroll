import { Link } from "react-router-dom";
import { CCard, CCardBody, CCardHeader, CCol, CContainer, CRow } from "@coreui/react";
import Logo from "../../components/Logo";

const FEATURES = [
  ["Employees", "Records, onboarding with a login account, role-based access."],
  ["Attendance", "Check-in and check-out, HR override, nightly absence marking."],
  ["Leave", "Apply, review and cancel, with balances counted in working days."],
  ["Payroll", "Single or bulk payslip generation with configurable rates."],
];

const SECURITY = [
  "Short-lived JWT access tokens with rotating refresh tokens in HttpOnly cookies",
  "Reuse of a spent refresh token revokes every token from that login",
  "Four ranked roles, enforced on URLs and again on controller methods",
  "Login rate limiting with temporary lockout, BCrypt password hashing",
  "Audit trail for security events, payroll changes and sensitive reads",
];

const ARCHITECTURE = [
  ["Frontend", "React, TypeScript, Vite, CoreUI, served by nginx"],
  ["Backend", "Java 21, Spring Boot, Spring Security, Spring Data JPA"],
  ["Data", "PostgreSQL with Flyway migrations, Redis for tokens and rate limits"],
  ["Delivery", "Docker Compose, GitHub Actions: tests, image build, deploy over SSH"],
];

export default function AboutPage() {
  return (
    <div className="min-vh-100 bg-body-tertiary py-4">
      <CContainer style={{ maxWidth: 860 }}>
        <Link to="/" className="small">← Back to PayCore</Link>
        <h1 className="h3 mt-3 mb-1 d-flex align-items-center gap-2">
          <Logo size={34} />
          About PayCore
        </h1>
        <p className="text-body-secondary">
          A role-aware HR and payroll application, designed as a modular monolith.
        </p>

        <CRow className="g-3 mb-3">
          {FEATURES.map(([title, text]) => (
            <CCol sm={6} key={title}>
              <CCard className="h-100 border-0 shadow-sm">
                <CCardBody>
                  <h2 className="h6">{title}</h2>
                  <p className="small text-body-secondary mb-0">{text}</p>
                </CCardBody>
              </CCard>
            </CCol>
          ))}
        </CRow>

        <CCard className="border-0 shadow-sm mb-3">
          <CCardHeader className="fw-semibold">Architecture</CCardHeader>
          <CCardBody>
            {ARCHITECTURE.map(([layer, text], index) => (
              <div key={layer}>
                {index > 0 && <div className="text-center text-body-secondary">↓</div>}
                <div className="border rounded p-2">
                  <strong>{layer}</strong>
                  <span className="text-body-secondary"> · {text}</span>
                </div>
              </div>
            ))}
          </CCardBody>
        </CCard>

        <CCard className="border-0 shadow-sm mb-3">
          <CCardHeader className="fw-semibold">Security</CCardHeader>
          <CCardBody>
            <ul className="mb-0">
              {SECURITY.map((item) => (
                <li key={item}>{item}</li>
              ))}
            </ul>
          </CCardBody>
        </CCard>

        <p className="text-center small text-body-secondary mb-0">
          © 2026 Biprojit Mondal · All demo data is invented.
        </p>
      </CContainer>
    </div>
  );
}
