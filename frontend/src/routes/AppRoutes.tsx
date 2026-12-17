import { Routes, Route, Navigate } from "react-router-dom";

// Auth pages
import LoginPage         from "../views/auth/LoginPage";
import ForgotPasswordPage from "../views/auth/ForgotPasswordPage";
import ResetPasswordPage  from "../views/auth/ResetPasswordPage";
import ChangePasswordPage from "../views/auth/ChangePasswordPage";

// App pages
import DashboardPage    from "../views/dashboard/DashboardPage";
import EmployeePage     from "../views/employees/EmployeePage";
import AttendancePage   from "../views/attendance/AttendancePage";
import LeavePage        from "../views/leaves/LeavePage";
import MyLeavesPage     from "../views/leaves/MyLeavesPage";
import PayrollPage      from "../views/payroll/PayrollPage";
import MyPayslipsPage   from "../views/payroll/MyPayslipsPage";
import AuditLogPage     from "../views/audit/AuditLogPage";
import AboutPage        from "../views/about/AboutPage";
import ChatSearchPage   from "../views/chat/ChatSearchPage";
import ProfilePage      from "../views/profile/ProfilePage";
import LandingPage      from "../views/landing/LandingPage";
import MessagesPage     from "../views/messages/MessagesPage";
import CallHistoryPage  from "../views/calls/CallHistoryPage";
import OrgChartPage     from "../views/org/OrgChartPage";

// Layout & guards
import DefaultLayout  from "../layout/DefaultLayout";
import ProtectedRoute from "./ProtectedRoute";
import { MANAGER_ROLES } from "../auth/types";

const AppRoutes = () => {
  return (
    <Routes>
      {/* ── Public routes ──────────────────────────────────────── */}
      <Route path="/login"          element={<LoginPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password"  element={<ResetPasswordPage />} />
      <Route path="/about"           element={<AboutPage />} />
      <Route path="/"                element={<LandingPage />} />

      {/* ── Protected routes (require login) ───────────────────── */}
      <Route
        element={
          <ProtectedRoute>
            <DefaultLayout />
          </ProtectedRoute>
        }
      >

        {/* Overview */}
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="ask"       element={<ChatSearchPage />} />
        <Route path="messages/:conversationId?" element={<MessagesPage />} />
        <Route path="calls"     element={<CallHistoryPage />} />
        <Route path="org-chart" element={<OrgChartPage />} />

        {/* HR Management */}
        <Route
          path="employees"
          element={
            <ProtectedRoute roles={MANAGER_ROLES}>
              <EmployeePage />
            </ProtectedRoute>
          }
        />
        <Route path="attendance" element={<AttendancePage />} />
        <Route path="leaves"     element={<LeavePage />} />
        <Route path="payroll"    element={<PayrollPage />} />

        {/* Security (SUPER_ADMIN only; the API enforces this too) */}
        <Route
          path="audit-logs"
          element={
            <ProtectedRoute roles={["SUPER_ADMIN"]}>
              <AuditLogPage />
            </ProtectedRoute>
          }
        />

        {/* My Account */}
        <Route path="profile"         element={<ProfilePage />} />
        <Route path="my-leaves"       element={<MyLeavesPage />} />
        <Route path="my-payslips"     element={<MyPayslipsPage />} />
        <Route path="change-password" element={<ChangePasswordPage />} />
      </Route>

      {/* ── Fallback ────────────────────────────────────────────── */}
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
    </Routes>
  );
};

export default AppRoutes;
