import { Link, Navigate } from "react-router-dom";
import { CContainer } from "@coreui/react";
import {
  cilCalendar,
  cilClock,
  cilDescription,
  cilGraph,
  cilPeople,
  cilShieldAlt,
} from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import DemoSignIn from "../../components/DemoSignIn";
import Logo from "../../components/Logo";
import ThemeToggle from "../../components/ThemeToggle";
import { isAuthenticated } from "../../auth/authStorage";
import { isDemoMode } from "../../auth/demo";

const FEATURES = [
  [cilPeople, "Employees", "Records and onboarding, with a login account sent by email invitation."],
  [cilClock, "Attendance", "Check-in and check-out, HR corrections and absences marked every night."],
  [cilCalendar, "Leave", "Apply, review and cancel, with balances counted in working days."],
  [cilDescription, "Payslips", "Generate one or all, then download each as a branded PDF."],
  [cilGraph, "Dashboard", "Who is in today, pending leave and net payroll for the last six months."],
  [cilShieldAlt, "Security", "Four roles, rotating refresh tokens and an audit trail of sensitive actions."],
] as const;

const STACK = ["Java 21", "Spring Boot", "React", "TypeScript", "PostgreSQL", "Redis", "Docker", "GitHub Actions"];

/** The page at "/" for visitors who are not signed in. */
export default function LandingPage() {
  // A signed-in user already knows the product, so skip the introduction.
  if (isAuthenticated()) return <Navigate to="/dashboard" replace />;

  return (
    <div className="landing">
      <header className="py-3">
        <CContainer className="d-flex align-items-center gap-3">
          <Link to="/" className="d-flex align-items-center gap-2 fs-4 fw-semibold text-decoration-none text-body">
            <Logo size={32} />
            PayCore
          </Link>
          <nav className="ms-auto d-flex align-items-center gap-2 gap-sm-3">
            <Link to="/about" className="text-decoration-none">
              About
            </Link>
            <Link to="/login" className="text-decoration-none">
              Sign in
            </Link>
            <ThemeToggle />
          </nav>
        </CContainer>
      </header>

      <main>
        <section className="landing-hero py-5">
          <CContainer>
            <div className="row align-items-center gy-4 gx-lg-5">
              <div className="col-lg-5">
                <h1 className="display-5 fw-bold mb-3">People, attendance and pay in one place.</h1>
                <p className="lead text-body-secondary mb-4">
                  PayCore is an HR and payroll application for small teams: who is in, who is on leave
                  and what everyone is paid, with the right access for every role.
                </p>
                <DemoSignIn />
                {isDemoMode() && (
                  <p className="small text-body-secondary mt-3 mb-0">
                    A portfolio demo with fictional data, read-only. Please do not enter a real password.
                  </p>
                )}
              </div>
              <div className="col-lg-7">
                <img
                  src="/landing/dashboard.png"
                  alt="The PayCore dashboard with attendance and payroll charts"
                  className="landing-shot w-100"
                  width={1280}
                  height={800}
                />
              </div>
            </div>
          </CContainer>
        </section>

        <section className="py-5">
          <CContainer>
            <h2 className="h3 text-center mb-4">Everything an HR team does each month</h2>
            <div className="row g-4">
              {FEATURES.map(([icon, title, text]) => (
                <div key={title} className="col-sm-6 col-lg-4">
                  <div className="landing-feature h-100 p-4">
                    <span className="landing-feature-icon mb-3">
                      <CIcon icon={icon} size="lg" />
                    </span>
                    <h3 className="h5">{title}</h3>
                    <p className="text-body-secondary mb-0">{text}</p>
                  </div>
                </div>
              ))}
            </div>
          </CContainer>
        </section>

        <section className="py-5 bg-body-tertiary">
          <CContainer>
            <div className="row align-items-center gy-4 gx-lg-5">
              <div className="col-lg-6">
                <img
                  src="/landing/payslip.png"
                  alt="A payslip PDF for one employee"
                  className="landing-shot landing-payslip d-block mx-auto"
                  loading="lazy"
                />
              </div>
              <div className="col-lg-6">
                <h2 className="h3 mb-3">Payslips employees can keep</h2>
                <p className="text-body-secondary">
                  Payroll is generated from salary, attendance and approved leave. HR reviews a draft,
                  finalises it, and only then can the employee download the PDF. Each employee sees
                  only their own.
                </p>
                <img
                  src="/landing/payroll.png"
                  alt="The payroll list with draft and paid payslips"
                  className="landing-shot w-100 mt-3"
                  loading="lazy"
                />
              </div>
            </div>
          </CContainer>
        </section>

        <section className="py-5 text-center">
          <CContainer>
            <h2 className="h3 mb-3">Built with</h2>
            <div className="d-flex flex-wrap justify-content-center gap-2 mb-4">
              {STACK.map((name) => (
                <span key={name} className="badge rounded-pill text-bg-light border fs-6 fw-normal">
                  {name}
                </span>
              ))}
            </div>
            <DemoSignIn className="d-flex justify-content-center" />
          </CContainer>
        </section>
      </main>

      <footer className="py-4 border-top text-center small text-body-secondary">
        Built by Biprojit Mondal ·{" "}
        <a href="https://github.com/bipro77/hrm-payroll" rel="noreferrer">
          Source on GitHub
        </a>{" "}
        · <Link to="/about">About this project</Link>
      </footer>
    </div>
  );
}
