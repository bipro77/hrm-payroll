import { Navigate, useLocation } from "react-router-dom";
import type { ReactNode } from "react";
import { getAuthSession, getRole, isAuthenticated } from "../auth/authStorage";
import type { Role } from "../auth/types";

interface Props {
  children: ReactNode;
  /**
   * When set, only these roles may open the route; anyone else is sent to the dashboard.
   * This is a convenience for the UI. The API enforces the real access rules.
   */
  roles?: Role[];
}

export default function ProtectedRoute({ children, roles }: Props) {
  const location = useLocation();

  if (!isAuthenticated()) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  // A temporary password has to be replaced first; the API refuses everything else until then.
  if (getAuthSession()?.mustChangePassword && location.pathname !== "/change-password") {
    return <Navigate to="/change-password" replace />;
  }

  if (roles) {
    const role = getRole();
    if (role === null || !roles.includes(role)) {
      return <Navigate to="/dashboard" replace />;
    }
  }

  return children;
}
