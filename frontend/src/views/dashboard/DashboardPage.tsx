import { useEffect, useState } from "react";
import { NavLink } from "react-router-dom";
import {
  CCard,
  CCardBody,
  CCardHeader,
  CCol,
  CRow,
  CSpinner,
  CBadge,
  CButton,
  CAlert,
} from "@coreui/react";
import API from "../../api/axios";
import { getAuthSession, getRole } from "../../auth/authStorage";
import type { Role } from "../../auth/types";

// ── Types ────────────────────────────────────────────────────────────────────

interface DashboardStats {
  totalEmployees: number;
  presentToday: number;
  pendingLeaves: number;
  payrollThisMonth: number;
}

interface RecentLeave {
  id: number;
  employeeName: string;
  leaveType: string;
  startDate: string;
  endDate: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
}

// ── Constants ────────────────────────────────────────────────────────────────

const ROLE_LABELS: Record<Role, string> = {
  SUPER_ADMIN: "Super Admin",
  ADMIN: "Admin",
  HR_MANAGER: "HR Manager",
  EMPLOYEE: "Employee",
};

const MANAGER_ROLES: Role[] = ["SUPER_ADMIN", "ADMIN", "HR_MANAGER"];

const STATUS_COLORS: Record<RecentLeave["status"], "warning" | "success" | "danger"> = {
  PENDING: "warning",
  APPROVED: "success",
  REJECTED: "danger",
};

// ── Stat Card ────────────────────────────────────────────────────────────────

interface StatCardProps {
  title: string;
  value: number | string;
  icon: string;
  color: string;
  loading: boolean;
}

function StatCard({ title, value, icon, color, loading }: StatCardProps) {
  return (
    <CCard className="h-100 border-0 shadow-sm">
      <CCardBody className="d-flex align-items-center gap-3 p-4">
        <div
          className={`d-flex align-items-center justify-content-center rounded-3 bg-${color} bg-opacity-10`}
          style={{ width: 56, height: 56, fontSize: 24, flexShrink: 0 }}
        >
          {icon}
        </div>
        <div>
          <div className="text-body-secondary small mb-1">{title}</div>
          {loading ? (
            <CSpinner size="sm" />
          ) : (
            <div className="fw-bold fs-4">{value}</div>
          )}
        </div>
      </CCardBody>
    </CCard>
  );
}

// ── Main Component ───────────────────────────────────────────────────────────

const DashboardPage = () => {
  const session = getAuthSession();
  const role = getRole();
  const isManager = role !== null && MANAGER_ROLES.includes(role);

  const roleLabel = session ? ROLE_LABELS[session.role] : "Unknown";
  const greeting = getGreeting();

  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [recentLeaves, setRecentLeaves] = useState<RecentLeave[]>([]);
  const [statsLoading, setStatsLoading] = useState(true);
  const [leavesLoading, setLeavesLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!isManager) {
      setStatsLoading(false);
      setLeavesLoading(false);
      return;
    }

    // Load stats
    Promise.all([
      API.get<{ total: number }>("/employees?size=1"),
      API.get<{ content: unknown[]; totalElements: number }>("/attendance/today/summary"),
      API.get<{ totalElements: number }>("/leave?status=PENDING&size=1"),
      API.get<{ totalElements: number }>("/payroll/current-month?size=1"),
    ])
      .then(([empRes, attRes, leaveRes, payRes]) => {
        setStats({
          totalEmployees: empRes.data?.total ?? 0,
          presentToday:   attRes.data?.totalElements ?? 0,
          pendingLeaves:  leaveRes.data?.totalElements ?? 0,
          payrollThisMonth: payRes.data?.totalElements ?? 0,
        });
      })
      .catch(() => setError("Could not load dashboard stats."))
      .finally(() => setStatsLoading(false));

    // Load recent leave requests
    API.get<{ content: RecentLeave[] }>("/leave?size=5&sort=createdAt,desc")
      .then((res) => setRecentLeaves(res.data?.content ?? []))
      .catch(() => {/* non-critical, silently ignore */})
      .finally(() => setLeavesLoading(false));
  }, [isManager]);

  return (
    <div className="py-2">

      {/* ── Welcome Banner ───────────────────────────────────── */}
      <CRow className="mb-4">
        <CCol>
          <h4 className="mb-1 fw-semibold">
            {greeting}, {session?.username} 👋
          </h4>
          <p className="text-body-secondary mb-0">
            You are logged in as <strong>{roleLabel}</strong>.
            {isManager
              ? " Here's your HR overview for today."
              : " Manage your leaves and payslips below."}
          </p>
        </CCol>
      </CRow>

      {error && (
        <CAlert color="warning" className="mb-4">
          {error}
        </CAlert>
      )}

      {/* ── Stat Cards (managers only) ───────────────────────── */}
      {isManager && (
        <CRow className="g-3 mb-4">
          <CCol xs={12} sm={6} xl={3}>
            <StatCard
              title="Total Employees"
              value={stats?.totalEmployees ?? 0}
              icon="👥"
              color="primary"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={12} sm={6} xl={3}>
            <StatCard
              title="Present Today"
              value={stats?.presentToday ?? 0}
              icon="🕐"
              color="success"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={12} sm={6} xl={3}>
            <StatCard
              title="Pending Leaves"
              value={stats?.pendingLeaves ?? 0}
              icon="📋"
              color="warning"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={12} sm={6} xl={3}>
            <StatCard
              title="Payroll This Month"
              value={stats?.payrollThisMonth ?? 0}
              icon="💰"
              color="info"
              loading={statsLoading}
            />
          </CCol>
        </CRow>
      )}

      {/* ── Recent Leave Requests (managers only) ────────────── */}
      {isManager && (
        <CRow className="mb-4">
          <CCol xs={12}>
            <CCard className="border-0 shadow-sm">
              <CCardHeader className="d-flex align-items-center justify-content-between bg-transparent border-bottom py-3">
                <span className="fw-semibold">📋 Recent Leave Requests</span>
                <CButton
                  color="primary"
                  variant="outline"
                  size="sm"
                  as={NavLink as never}
                  to="/leaves"
                >
                  View All
                </CButton>
              </CCardHeader>
              <CCardBody className="p-0">
                {leavesLoading ? (
                  <div className="d-flex justify-content-center p-4">
                    <CSpinner size="sm" />
                  </div>
                ) : recentLeaves.length === 0 ? (
                  <p className="text-body-secondary text-center py-4 mb-0">
                    No leave requests found.
                  </p>
                ) : (
                  <table className="table table-hover mb-0">
                    <thead className="table-light">
                      <tr>
                        <th className="ps-4">Employee</th>
                        <th>Type</th>
                        <th>From</th>
                        <th>To</th>
                        <th>Status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {recentLeaves.map((leave) => (
                        <tr key={leave.id}>
                          <td className="ps-4 fw-medium">{leave.employeeName}</td>
                          <td className="text-body-secondary">{leave.leaveType}</td>
                          <td className="text-body-secondary">{formatDate(leave.startDate)}</td>
                          <td className="text-body-secondary">{formatDate(leave.endDate)}</td>
                          <td>
                            <CBadge color={STATUS_COLORS[leave.status]}>
                              {leave.status}
                            </CBadge>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}
              </CCardBody>
            </CCard>
          </CCol>
        </CRow>
      )}

      {/* ── Quick Actions (all roles) ─────────────────────────── */}
      <CRow>
        <CCol xs={12}>
          <CCard className="border-0 shadow-sm">
            <CCardHeader className="bg-transparent border-bottom py-3">
              <span className="fw-semibold">⚡ Quick Actions</span>
            </CCardHeader>
            <CCardBody className="d-flex flex-wrap gap-2 p-3">
              {isManager && (
                <>
                  <CButton color="primary" as={NavLink as never} to="/employees">
                    👥 Manage Employees
                  </CButton>
                  <CButton color="success" as={NavLink as never} to="/attendance">
                    🕐 View Attendance
                  </CButton>
                  <CButton color="warning" as={NavLink as never} to="/leaves">
                    📋 Review Leaves
                  </CButton>
                  <CButton color="info" as={NavLink as never} to="/payroll">
                    💰 Run Payroll
                  </CButton>
                </>
              )}
              <CButton color="secondary" variant="outline" as={NavLink as never} to="/my-leaves">
                🏖️ Apply for Leave
              </CButton>
              <CButton color="secondary" variant="outline" as={NavLink as never} to="/my-payslips">
                🧾 View My Payslips
              </CButton>
            </CCardBody>
          </CCard>
        </CCol>
      </CRow>

    </div>
  );
};

// ── Helpers ──────────────────────────────────────────────────────────────────

function getGreeting(): string {
  const hour = new Date().getHours();
  if (hour < 12) return "Good morning";
  if (hour < 17) return "Good afternoon";
  return "Good evening";
}

function formatDate(dateStr: string): string {
  if (!dateStr) return "—";
  return new Date(dateStr).toLocaleDateString("en-GB", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

export default DashboardPage;
