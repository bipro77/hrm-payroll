import { CCard, CCardBody, CCol, CRow } from "@coreui/react";
import { getAuthSession } from "../../auth/authStorage";
import type { Role } from "../../auth/types";

const roleLabels: Record<Role, string> = {
  SUPER_ADMIN: "Super Admin",
  ADMIN: "Admin",
  HR_MANAGER: "HR Manager",
  EMPLOYEE: "Employee",
};

const DashboardPage = () => {
  const session = getAuthSession();
  const roleLabel = session ? roleLabels[session.role] : "Unknown";
  const userLabel = `👤 ${session?.username || "Unknown user"} | ${roleLabel}`;

  return (
    <CRow>
      <CCol xs={12}>
          <CCard>
          <CCardBody className="d-flex align-items-center">
            <div className="fw-semibold text-body-secondary">{userLabel}</div>
          </CCardBody>
        </CCard>
      </CCol>
    </CRow>
  );
};

export default DashboardPage;
