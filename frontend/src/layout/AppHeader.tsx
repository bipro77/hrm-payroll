import { NavLink, useNavigate } from "react-router-dom";
import {
  CButton,
  CContainer,
  CHeader,
  CHeaderNav,
  CHeaderToggler,
  CNavItem,
  CNavLink,
} from "@coreui/react";
import { clearAuthSession, getAuthSession } from "../auth/authStorage";
import type { Role } from "../auth/types";

const roleLabels: Record<Role, string> = {
  SUPER_ADMIN: "Super Admin",
  ADMIN: "Admin",
  HR_MANAGER: "HR Manager",
  EMPLOYEE: "Employee",
};

interface AppHeaderProps {
  onSidebarToggle: () => void;
}

const AppHeader = ({ onSidebarToggle }: AppHeaderProps) => {
  const navigate = useNavigate();
  const session = getAuthSession();
  const roleLabel = session ? roleLabels[session.role] : "Unknown";
  const userLabel = `👤 ${session?.username || "Unknown user"} | ${roleLabel}`;

  const handleLogout = () => {
    clearAuthSession();
    navigate("/login", { replace: true });
  };

  return (
    <CHeader position="sticky" className="app-header mb-4 p-0 border-bottom">
      <CContainer fluid className="px-4">
        <CHeaderToggler
          className="me-3"
          aria-label="Toggle sidebar"
          onClick={onSidebarToggle}
        >
          <span className="navbar-toggler-icon" />
        </CHeaderToggler>

        <CHeaderNav>
          <CNavItem>
            <CNavLink to="/dashboard" as={NavLink}>
              Dashboard
            </CNavLink>
          </CNavItem>
          <CNavItem>
            <CNavLink to="/employees" as={NavLink}>
              Employees
            </CNavLink>
          </CNavItem>
        </CHeaderNav>

        <CHeaderNav className="ms-auto align-items-center gap-3">
          <div className="d-none d-sm-flex fw-semibold text-body-secondary text-truncate">
            {userLabel}
          </div>
          <CButton color="secondary" variant="outline" size="sm" onClick={handleLogout}>
            Logout
          </CButton>
        </CHeaderNav>
      </CContainer>
    </CHeader>
  );
};

export default AppHeader;
