import { NavLink } from "react-router-dom";
import {
  CNavGroup,
  CNavItem,
  CNavTitle,
  CSidebar,
  CSidebarBrand,
  CSidebarHeader,
  CSidebarNav,
} from "@coreui/react";
import { getRole } from "../auth/authStorage";
import { MANAGER_ROLES } from "../auth/types";
import Logo from "../components/Logo";

interface AppSidebarProps {
  visible: boolean;
  onVisibleChange: (visible: boolean) => void;
}

/**
 * Sidebar nav item using React Router NavLink directly.
 * CoreUI's CNavLink `as={NavLink}` does not reliably propagate the `to` prop
 * in CoreUI v5 — using NavLink directly avoids the broken active-state and
 * click issues.
 */
function SidebarLink({ to, children }: { to: string; children: React.ReactNode }) {
  return (
    <CNavItem>
      <NavLink
        to={to}
        className={({ isActive }) =>
          "nav-link" + (isActive ? " active" : "")
        }
      >
        {children}
      </NavLink>
    </CNavItem>
  );
}

const AppSidebar = ({ visible, onVisibleChange }: AppSidebarProps) => {
  const role = getRole();
  const isManager = role !== null && MANAGER_ROLES.includes(role);

  return (
    <CSidebar
      className="app-sidebar border-end"
      colorScheme="dark"
      position="fixed"
      visible={visible}
      onVisibleChange={onVisibleChange}
    >
      <CSidebarHeader className="border-bottom">
        <CSidebarBrand
          as={NavLink}
          to="/dashboard"
          className="d-flex align-items-center gap-2 text-decoration-none"
        >
          <Logo size={28} inverse />
          PayCore
        </CSidebarBrand>
      </CSidebarHeader>

      <CSidebarNav>

        {/* ── Overview ─────────────────────────────────────────── */}
        <CNavTitle>Overview</CNavTitle>
        <SidebarLink to="/dashboard">📊 Dashboard</SidebarLink>

        {/* ── HR Management (managers only) ─────────────────────── */}
        {isManager && (
          <>
            <CNavTitle>HR Management</CNavTitle>
            <SidebarLink to="/employees">👥 Employees</SidebarLink>
            <SidebarLink to="/attendance">🕐 Attendance</SidebarLink>

            <CNavGroup toggler="📋 Leave">
              <SidebarLink to="/leaves">Manage Leaves</SidebarLink>
            </CNavGroup>

            <CNavGroup toggler="💰 Payroll">
              <SidebarLink to="/payroll">Manage Payroll</SidebarLink>
            </CNavGroup>
          </>
        )}

        {/* ── Security (super admin only) ───────────────────────── */}
        {role === "SUPER_ADMIN" && (
          <>
            <CNavTitle>Security</CNavTitle>
            <SidebarLink to="/audit-logs">🛡️ Audit Log</SidebarLink>
          </>
        )}

        {/* ── My Account (all roles) ────────────────────────────── */}
        <CNavTitle>My Account</CNavTitle>
        {!isManager && <SidebarLink to="/attendance">🕐 Attendance</SidebarLink>}
        <SidebarLink to="/my-leaves">🏖️ My Leaves</SidebarLink>
        <SidebarLink to="/my-payslips">🧾 My Payslips</SidebarLink>
        <SidebarLink to="/change-password">🔑 Change Password</SidebarLink>
        <SidebarLink to="/about">ℹ️ About</SidebarLink>

      </CSidebarNav>
    </CSidebar>
  );
};

export default AppSidebar;
