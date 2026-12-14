import { useEffect, useState } from "react";
import { NavLink } from "react-router-dom";
import {
  CCard,
  CCardBody,
  CCardHeader,
  CCol,
  CRow,
  CPlaceholder,
  CSpinner,
  CButton,
  CAlert,
} from "@coreui/react";
import {
  cilBeachAccess,
  cilCalendar,
  cilClock,
  cilDescription,
  cilMoney,
  cilPeople,
} from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import API from "../../api/axios";
import PersonName from "../../components/Avatar";
import StatusBadge from "../../components/StatusBadge";
import { formatDate } from "../../utils/format";
import DashboardCharts, { type DashboardSummary } from "./DashboardCharts";
import { getAuthSession, getRole } from "../../auth/authStorage";
import type { Role } from "../../auth/types";
import CardTable from "../../components/CardTable";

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

// ── Stat Card ────────────────────────────────────────────────────────────────

interface StatCardProps {
  title: string;
  value: number | string;
  icon: string[];
  color: string;
  loading: boolean;
}

function StatCard({ title, value, icon, color, loading }: StatCardProps) {
  return (
    <CCard className="h-100 border-0 shadow-sm">
      <CCardBody className="d-flex flex-column flex-sm-row align-items-center text-center text-sm-start gap-2 gap-sm-3 p-3 p-sm-4">
        <div
          className={`d-flex align-items-center justify-content-center rounded-3 bg-${color} bg-opacity-10`}
          style={{ width: 56, height: 56, flexShrink: 0 }}
        >
          <CIcon icon={icon} size="xl" className={`text-${color}`} />
        </div>
        <div>
          <div className="text-body-secondary small mb-1">{title}</div>
          {loading ? (
            <CPlaceholder animation="glow" className="d-block">
              <CPlaceholder style={{ width: 48, height: 24 }} />
            </CPlaceholder>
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
  // Only managers load stats, so only they start in the loading state. This avoids setting
  // state synchronously inside the effect for everyone else.
  const [statsLoading, setStatsLoading] = useState(isManager);
  const [leavesLoading, setLeavesLoading] = useState(isManager);
  const [error, setError] = useState("");
  const [summary, setSummary] = useState<DashboardSummary | null>(null);

  useEffect(() => {
    if (!isManager) return;

    // Current period for the payroll stat
    const now = new Date();
    const month = now.getMonth() + 1;
    const year = now.getFullYear();

    // Load stats
    Promise.all([
      API.get<{ totalElements: number }>("/employees?size=1"),
      API.get<{ count: number }>("/attendance/today/count"),
      API.get<{ totalElements: number }>("/leaves?status=PENDING&size=1"),
      API.get<{ totalElements: number }>(`/payroll?month=${month}&year=${year}&size=1`),
    ])
      .then(([empRes, attRes, leaveRes, payRes]) => {
        setStats({
          totalEmployees: empRes.data?.totalElements ?? 0,
          presentToday:   attRes.data?.count ?? 0,
          pendingLeaves:  leaveRes.data?.totalElements ?? 0,
          payrollThisMonth: payRes.data?.totalElements ?? 0,
        });
      })
      .catch(() => setError("Could not load dashboard stats."))
      .finally(() => setStatsLoading(false));

    API.get<DashboardSummary>("/dashboard/summary")
      .then((res) => setSummary(res.data))
      .catch(() => setError("Could not load dashboard charts."));

    // Load recent leave requests (newest first)
    API.get<{ content: RecentLeave[] }>("/leaves?size=5")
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
            {greeting}, {session?.username}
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
          <CCol xs={6} xl={3}>
            <StatCard
              title="Total Employees"
              value={stats?.totalEmployees ?? 0}
              icon={cilPeople}
              color="primary"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={6} xl={3}>
            <StatCard
              title="Present Today"
              value={
                summary?.attendance.at(-1)?.workingDay === false && !stats?.presentToday
                  ? "Weekend / holiday"
                  : (stats?.presentToday ?? 0)
              }
              icon={cilClock}
              color="success"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={6} xl={3}>
            <StatCard
              title="Pending Leaves"
              value={stats?.pendingLeaves ?? 0}
              icon={cilCalendar}
              color="warning"
              loading={statsLoading}
            />
          </CCol>
          <CCol xs={6} xl={3}>
            <StatCard
              title="Payslips This Month"
              value={stats?.payrollThisMonth ?? 0}
              icon={cilMoney}
              color="info"
              loading={statsLoading}
            />
          </CCol>
        </CRow>
      )}

      {isManager && summary && <DashboardCharts summary={summary} />}

      {/* ── Recent Leave Requests (managers only) ────────────── */}
      {isManager && (
        <CRow className="mb-4">
          <CCol xs={12}>
            <CCard className="border-0 shadow-sm">
              <CCardHeader className="d-flex align-items-center justify-content-between bg-transparent border-bottom py-3">
                <span className="fw-semibold">Recent Leave Requests</span>
                <CButton
                  color="primary"
                  variant="outline"
                  size="sm"
                  as={NavLink}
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
                  <CardTable>
                    <div className="table-responsive">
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
                              <td className="ps-4 fw-medium text-nowrap"><PersonName name={leave.employeeName} /></td>
                              <td className="text-body-secondary">{leave.leaveType}</td>
                              <td className="text-body-secondary">{formatDate(leave.startDate)}</td>
                              <td className="text-body-secondary">{formatDate(leave.endDate)}</td>
                              <td>
                                <StatusBadge status={leave.status} />
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </CardTable>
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
              <span className="fw-semibold">Quick Actions</span>
            </CCardHeader>
            <CCardBody className="d-flex flex-wrap gap-2 p-3">
              {isManager && (
                <>
                  <CButton color="primary" as={NavLink} to="/employees">
                    <CIcon icon={cilPeople} className="me-2" />Manage Employees
                  </CButton>
                  <CButton color="primary" variant="outline" as={NavLink} to="/attendance">
                    <CIcon icon={cilClock} className="me-2" />View Attendance
                  </CButton>
                  <CButton color="primary" variant="outline" as={NavLink} to="/leaves">
                    <CIcon icon={cilCalendar} className="me-2" />Review Leaves
                  </CButton>
                  <CButton color="primary" variant="outline" as={NavLink} to="/payroll">
                    <CIcon icon={cilMoney} className="me-2" />Run Payroll
                  </CButton>
                </>
              )}
              <CButton color="secondary" variant="outline" as={NavLink} to="/my-leaves">
                <CIcon icon={cilBeachAccess} className="me-2" />Apply for Leave
              </CButton>
              <CButton color="secondary" variant="outline" as={NavLink} to="/my-payslips">
                <CIcon icon={cilDescription} className="me-2" />View My Payslips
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

export default DashboardPage;
