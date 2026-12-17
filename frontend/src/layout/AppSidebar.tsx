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
import {
  cilBeachAccess,
  cilChatBubble,
  cilPhone,
  cilSitemap,
  cilSearch,
  cilCalendar,
  cilClock,
  cilDescription,
  cilInfo,
  cilLockLocked,
  cilMoney,
  cilPeople,
  cilShieldAlt,
  cilSpeedometer,
  cilUser,
} from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import { useMessaging } from "../messaging/context";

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
  const { unread } = useMessaging();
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
        <SidebarLink to="/dashboard"><CIcon icon={cilSpeedometer} customClassName="nav-icon" />Dashboard</SidebarLink>
        <SidebarLink to="/ask"><CIcon icon={cilSearch} customClassName="nav-icon" />Ask PayCore</SidebarLink>
        <SidebarLink to="/messages">
          <CIcon icon={cilChatBubble} customClassName="nav-icon" />Messages
          {unread > 0 && <span className="badge bg-primary ms-auto">{unread}</span>}
        </SidebarLink>
        <SidebarLink to="/calls"><CIcon icon={cilPhone} customClassName="nav-icon" />Calls</SidebarLink>
        <SidebarLink to="/org-chart"><CIcon icon={cilSitemap} customClassName="nav-icon" />Org chart</SidebarLink>

        {/* ── HR Management (managers only) ─────────────────────── */}
        {isManager && (
          <>
            <CNavTitle>HR Management</CNavTitle>
            <SidebarLink to="/employees"><CIcon icon={cilPeople} customClassName="nav-icon" />Employees</SidebarLink>
            <SidebarLink to="/attendance"><CIcon icon={cilClock} customClassName="nav-icon" />Attendance</SidebarLink>

            <CNavGroup toggler={<><CIcon icon={cilCalendar} customClassName="nav-icon" />Leave</>}>
              <SidebarLink to="/leaves">Manage Leaves</SidebarLink>
            </CNavGroup>

            <CNavGroup toggler={<><CIcon icon={cilMoney} customClassName="nav-icon" />Payroll</>}>
              <SidebarLink to="/payroll">Manage Payroll</SidebarLink>
            </CNavGroup>
          </>
        )}

        {/* ── Security (super admin only) ───────────────────────── */}
        {role === "SUPER_ADMIN" && (
          <>
            <CNavTitle>Security</CNavTitle>
            <SidebarLink to="/audit-logs"><CIcon icon={cilShieldAlt} customClassName="nav-icon" />Audit Log</SidebarLink>
          </>
        )}

        {/* ── My Account (all roles) ────────────────────────────── */}
        <CNavTitle>My Account</CNavTitle>
        <SidebarLink to="/profile"><CIcon icon={cilUser} customClassName="nav-icon" />My Profile</SidebarLink>
        {!isManager && <SidebarLink to="/attendance"><CIcon icon={cilClock} customClassName="nav-icon" />Attendance</SidebarLink>}
        <SidebarLink to="/my-leaves"><CIcon icon={cilBeachAccess} customClassName="nav-icon" />My Leaves</SidebarLink>
        <SidebarLink to="/my-payslips"><CIcon icon={cilDescription} customClassName="nav-icon" />My Payslips</SidebarLink>
        <SidebarLink to="/change-password"><CIcon icon={cilLockLocked} customClassName="nav-icon" />Change Password</SidebarLink>
        <SidebarLink to="/about"><CIcon icon={cilInfo} customClassName="nav-icon" />About</SidebarLink>

      </CSidebarNav>
    </CSidebar>
  );
};

export default AppSidebar;
