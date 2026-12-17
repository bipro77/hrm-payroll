import { NavLink, useNavigate } from "react-router-dom";
import {
  CContainer,
  CDropdown,
  CDropdownDivider,
  CDropdownItem,
  CDropdownMenu,
  CDropdownToggle,
  CHeader,
  CHeaderNav,
  CHeaderToggler,
} from "@coreui/react";
import { cilAccountLogout, cilLockLocked, cilMenu, cilUser } from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import ThemeToggle from "../components/ThemeToggle";
import HeaderSearch from "./HeaderSearch";
import HeaderAvatar from "./HeaderAvatar";
import NotificationBell from "../notifications/NotificationBell";
import { logout } from "../auth/authService";
import { getAuthSession } from "../auth/authStorage";
import { ROLE_LABELS } from "../auth/types";

interface AppHeaderProps {
  onSidebarToggle: () => void;
}

const AppHeader = ({ onSidebarToggle }: AppHeaderProps) => {
  const navigate = useNavigate();
  const session = getAuthSession();
  const roleLabel = session ? ROLE_LABELS[session.role] : "Unknown";

  const handleLogout = async () => {
    try {
      await logout();
    } catch {
      // logout()'s finally block already cleared the local session —
      // navigate to login regardless of whether the API call succeeded
    }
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
          <CIcon icon={cilMenu} size="lg" />
        </CHeaderToggler>

        {/* Keeps the phone search icon beside the other controls instead of mid-header. */}
        <div className="d-lg-none flex-grow-1" />
        <HeaderSearch />

        <CHeaderNav className="ms-auto align-items-center gap-2">
          <NotificationBell />
          <ThemeToggle />
          <CDropdown variant="nav-item" alignment="end">
            <CDropdownToggle
              className="d-flex align-items-center gap-2 fw-semibold text-body-secondary text-nowrap"
              caret={false}
            >
              <HeaderAvatar username={session?.username ?? ""} />
              <span>{session?.username || "Unknown user"}</span>
              <span className="d-none d-sm-inline">| {roleLabel}</span>
            </CDropdownToggle>
            <CDropdownMenu>
              <CDropdownItem as={NavLink} to="/profile">
                <CIcon icon={cilUser} className="me-2" />
                My Profile
              </CDropdownItem>
              <CDropdownItem as={NavLink} to="/change-password">
                <CIcon icon={cilLockLocked} className="me-2" />
                Change Password
              </CDropdownItem>
              <CDropdownDivider />
              <CDropdownItem onClick={handleLogout} style={{ cursor: "pointer" }}>
                <CIcon icon={cilAccountLogout} className="me-2" />
                Logout
              </CDropdownItem>
            </CDropdownMenu>
          </CDropdown>
        </CHeaderNav>
      </CContainer>
    </CHeader>
  );
};

export default AppHeader;
