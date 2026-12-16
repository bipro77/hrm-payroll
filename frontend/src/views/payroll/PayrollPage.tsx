import { useEffect, useState } from "react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import { getRole } from "../../auth/authStorage";
import {
  CAlert,
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CCol,
  CFormInput,
  CFormLabel,
  CFormSelect,
  CFormTextarea,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
  CRow,
  CSpinner,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from "@coreui/react";
import { CIcon } from "@coreui/icons-react";
import { cilPencil, cilTrash, cilSearch } from "@coreui/icons";
import PayslipDownloadButton from "./PayslipDownloadButton";
import PayslipExplanation from "./PayslipExplanation";
import { DraftReviewButton, PayslipWarnings } from "./PayrollReview";
import StatusBadge from "../../components/StatusBadge";
import { formatMoney } from "../../utils/format";
import CardTable from "../../components/CardTable";
import { useToast } from "../../components/toast-context";
import TableSkeleton from "../../components/TableSkeleton";
import EmptyState from "../../components/EmptyState";

// ─────────────────────────────────────────────
// Types
// ─────────────────────────────────────────────

type PayrollStatus = "DRAFT" | "FINALIZED" | "PAID";

interface PayrollSummary {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeDepartment?: string;
  month: number;
  year: number;
  grossSalary: number;
  totalDeductions: number;
  netSalary: number;
  status: PayrollStatus;
  generatedAt: string;
}

interface PayrollDetail {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeDepartment?: string;
  employeeDesignation?: string;
  employeeEmail?: string;
  month: number;
  year: number;
  workingDays: number;
  presentDays: number;
  unpaidLeaveDays: number;
  absentDays?: number;
  basicSalary: number;
  hra: number;
  transportAllowance: number;
  medicalAllowance: number;
  grossSalary: number;
  pfDeduction: number;
  professionalTax: number;
  incomeTax: number;
  unpaidLeaveDeduction: number;
  absentDeduction?: number;
  totalDeductions: number;
  netSalary: number;
  status: PayrollStatus;
  generatedByUsername?: string;
  generatedAt: string;
  remarks?: string;
}

interface EmployeeOption {
  id: number;
  name: string;
  department?: string;
}

// ─────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────

const MONTH_NAMES = [
  "January", "February", "March", "April", "May", "June",
  "July", "August", "September", "October", "November", "December",
];

function monthLabel(month: number, year: number) {
  return `${MONTH_NAMES[month - 1]} ${year}`;
}

const currentYear = new Date().getFullYear();
const currentMonth = new Date().getMonth() + 1;

// ─────────────────────────────────────────────
// Component
// ─────────────────────────────────────────────

export default function PayrollPage() {
  const role = getRole();
  const isHR    = role === "HR_MANAGER" || role === "ADMIN" || role === "SUPER_ADMIN";
  const isAdmin = role === "ADMIN" || role === "SUPER_ADMIN";

  // ── List state ──────────────────────────────
  const [payrolls, setPayrolls]   = useState<PayrollSummary[]>([]);
  const [page, setPage]           = useState(0);
  const [total, setTotal]         = useState(0);
  const [loading, setLoading]     = useState(true);
  const [error, setError]         = useState("");
  const toast = useToast();

  // ── Filters ─────────────────────────────────
  const [filterMonth,  setFilterMonth]  = useState<string>("");
  const [filterYear,   setFilterYear]   = useState<string>("");
  const [filterStatus, setFilterStatus] = useState<string>("");

  // ── Employee list for generate dropdown ─────
  const [employees, setEmployees] = useState<EmployeeOption[]>([]);

  // ── Generate single modal ───────────────────
  const [showGenerate, setShowGenerate]     = useState(false);
  const [genEmployeeId, setGenEmployeeId]   = useState<string>("");
  const [genMonth, setGenMonth]             = useState<string>(String(currentMonth));
  const [genYear, setGenYear]               = useState<string>(String(currentYear));
  const [genRemarks, setGenRemarks]         = useState("");
  const [generating, setGenerating]         = useState(false);
  const [generateError, setGenerateError]   = useState("");

  // ── Bulk generate modal ─────────────────────
  const [showBulk, setShowBulk]           = useState(false);
  const [bulkMonth, setBulkMonth]         = useState<string>(String(currentMonth));
  const [bulkYear, setBulkYear]           = useState<string>(String(currentYear));
  const [bulkRemarks, setBulkRemarks]     = useState("");
  const [bulking, setBulking]             = useState(false);
  const [bulkError, setBulkError]         = useState("");

  // ── Status update modal ─────────────────────
  const [statusTarget, setStatusTarget]     = useState<PayrollSummary | null>(null);
  const [newStatus, setNewStatus]           = useState<string>("");
  const [statusRemarks, setStatusRemarks]   = useState("");
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [statusError, setStatusError]       = useState("");

  // ── Detail modal ────────────────────────────
  const [detail, setDetail]         = useState<PayrollDetail | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);

  const size = 10;

  // ── Load payrolls ───────────────────────────

  const loadPayrolls = () => {
    setLoading(true);
    setError("");

    const params: Record<string, string | number> = { page, size };
    if (filterMonth)  params.month  = filterMonth;
    if (filterYear)   params.year   = filterYear;
    if (filterStatus) params.status = filterStatus;

    API.get("/payroll", { params })
      .then((res) => {
        setPayrolls(res.data.content);
        setTotal(res.data.totalElements);
      })
      .catch(() => setError("Failed to load payroll records"))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadPayrolls(); }, [page]);

  // ── Load employees for generate dropdown ────

  const loadEmployees = () => {
    API.get("/employees", { params: { page: 0, size: 200, sortBy: "name" } })
      .then((res) => setEmployees(res.data.content))
      .catch(() => {/* silently fail — user will see empty dropdown */});
  };

  useEffect(() => {
    if (isHR) loadEmployees();
  }, []);

  // ── Apply filter ────────────────────────────

  const applyFilter = () => {
    setPage(0);
    loadPayrolls();
  };

  const clearFilter = () => {
    setFilterMonth("");
    setFilterYear("");
    setFilterStatus("");
    setPage(0);
  };

  // ── Open generate single modal ───────────────

  const openGenerate = () => {
    setGenerateError("");
    setGenEmployeeId("");
    setGenMonth(String(currentMonth));
    setGenYear(String(currentYear));
    setGenRemarks("");
    setShowGenerate(true);
  };

  const handleGenerate = async () => {
    if (!genEmployeeId) { setGenerateError("Please select an employee"); return; }

    setGenerating(true);
    setGenerateError("");

    try {
      await API.post("/payroll/generate", {
        employeeId: Number(genEmployeeId),
        month: Number(genMonth),
        year: Number(genYear),
        remarks: genRemarks || undefined,
      });
      toast.success("Payroll generated successfully");
      setShowGenerate(false);
      loadPayrolls();
    } catch (err) {
      setGenerateError(getApiErrorMessage(err, "Failed to generate payroll"));
    } finally {
      setGenerating(false);
    }
  };

  // ── Open bulk generate modal ─────────────────

  const openBulk = () => {
    setBulkError("");
    setBulkMonth(String(currentMonth));
    setBulkYear(String(currentYear));
    setBulkRemarks("");
    setShowBulk(true);
  };

  const handleBulkGenerate = async () => {
    setBulking(true);
    setBulkError("");

    try {
      const res = await API.post("/payroll/generate/bulk", {
        month: Number(bulkMonth),
        year: Number(bulkYear),
        remarks: bulkRemarks || undefined,
      });
      const count = res.data.length;
      toast.success(`Bulk generation complete — ${count} payroll record${count !== 1 ? "s" : ""} created`);
      setShowBulk(false);
      loadPayrolls();
    } catch (err) {
      setBulkError(getApiErrorMessage(err, "Bulk generation failed"));
    } finally {
      setBulking(false);
    }
  };

  // ── Open status update modal ─────────────────

  const openStatusUpdate = (payroll: PayrollSummary) => {
    setStatusError("");
    setStatusTarget(payroll);
    setNewStatus(payroll.status === "DRAFT" ? "FINALIZED" : "PAID");
    setStatusRemarks("");
  };

  const handleStatusUpdate = async () => {
    if (!statusTarget) return;

    setUpdatingStatus(true);
    setStatusError("");

    try {
      const res = await API.patch(`/payroll/${statusTarget.id}/status`, {
        status: newStatus,
        remarks: statusRemarks || undefined,
      });
      toast.success(`Payroll #${statusTarget.id} status updated to ${res.data.status}`);
      setStatusTarget(null);
      loadPayrolls();
    } catch (err) {
      setStatusError(getApiErrorMessage(err, "Status update failed"));
    } finally {
      setUpdatingStatus(false);
    }
  };

  // ── View full payslip detail ──────────────────

  const viewDetail = (payroll: PayrollSummary) => {
    setLoadingDetail(true);
    setDetail(null);

    API.get(`/payroll/${payroll.id}`)
      .then((res) => setDetail(res.data))
      .catch(() => setError("Failed to load payslip detail"))
      .finally(() => setLoadingDetail(false));
  };

  // ── Delete ────────────────────────────────────

  const handleDelete = async (payroll: PayrollSummary) => {
    if (!window.confirm(`Delete DRAFT payroll for ${payroll.employeeName} (${monthLabel(payroll.month, payroll.year)})?`)) return;

    setError("");

    try {
      await API.delete(`/payroll/${payroll.id}`);
      toast.success("Payroll record deleted");
      if (payrolls.length === 1 && page > 0) setPage((p) => p - 1);
      else loadPayrolls();
    } catch (err) {
      setError(getApiErrorMessage(err, "Failed to delete payroll"));
    }
  };

  // ─────────────────────────────────────────────
  // Render
  // ─────────────────────────────────────────────

  return (
    <>
      {/* ── Main card ── */}
      <CCard>
        <CCardHeader className="d-flex align-items-center justify-content-between flex-wrap gap-2">
          <strong>Payroll Management</strong>
          <span className="text-muted small">Total Records: {total}</span>
        </CCardHeader>

        <CCardBody>
          {error   && <CAlert color="danger"  dismissible onClose={() => setError("")}>{error}</CAlert>}

          {/* ── Filters ── */}
          <CRow className="mb-3 g-2 align-items-end">
            <CCol xs={6} md={2}>
              <CFormLabel className="mb-1">Month</CFormLabel>
              <CFormSelect value={filterMonth} onChange={(e) => setFilterMonth(e.target.value)}>
                <option value="">All</option>
                {MONTH_NAMES.map((m, i) => (
                  <option key={i + 1} value={String(i + 1)}>{m}</option>
                ))}
              </CFormSelect>
            </CCol>

            <CCol xs={6} md={2}>
              <CFormLabel className="mb-1">Year</CFormLabel>
              <CFormInput
                type="number"
                placeholder="e.g. 2025"
                value={filterYear}
                onChange={(e) => setFilterYear(e.target.value)}
              />
            </CCol>

            <CCol xs={12} sm={6} md={2}>
              <CFormLabel className="mb-1">Status</CFormLabel>
              <CFormSelect value={filterStatus} onChange={(e) => setFilterStatus(e.target.value)}>
                <option value="">All</option>
                <option value="DRAFT">Draft</option>
                <option value="FINALIZED">Finalized</option>
                <option value="PAID">Paid</option>
              </CFormSelect>
            </CCol>

            <CCol xs="auto">
              <CButton color="primary" onClick={applyFilter}>Apply</CButton>
            </CCol>

            <CCol xs="auto">
              <CButton color="secondary" variant="outline" onClick={clearFilter}>Clear</CButton>
            </CCol>

            {/* Generate buttons — HR+ only */}
            {isHR && (
              <>
                <CCol xs="auto" className="ms-sm-auto">
                  <CButton color="success" onClick={openGenerate}>+ Generate</CButton>
                </CCol>
                <CCol xs="auto">
                  <CButton color="info" variant="outline" onClick={openBulk}>Bulk Generate</CButton>
                </CCol>
                <CCol xs="auto">
                  <DraftReviewButton />
                </CCol>
              </>
            )}
          </CRow>

          {loading ? (
            <TableSkeleton />
          ) : (
            <>
              <CardTable>
                <CTable hover bordered responsive>
                  <CTableHead>
                    <CTableRow>
                      <CTableHeaderCell>#</CTableHeaderCell>
                      <CTableHeaderCell>Employee</CTableHeaderCell>
                      <CTableHeaderCell>Department</CTableHeaderCell>
                      <CTableHeaderCell>Period</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Gross</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Deductions</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Net Pay</CTableHeaderCell>
                      <CTableHeaderCell>Status</CTableHeaderCell>
                      <CTableHeaderCell>Actions</CTableHeaderCell>
                    </CTableRow>
                  </CTableHead>

                  <CTableBody>
                    {payrolls.length === 0 ? (
                      <CTableRow>
                        <CTableDataCell colSpan={9}>
<EmptyState title="No payroll records found" />
</CTableDataCell>
                      </CTableRow>
                    ) : (
                      payrolls.map((p) => (
                        <CTableRow key={p.id}>
                          <CTableDataCell>{p.id}</CTableDataCell>
                          <CTableDataCell>{p.employeeName}</CTableDataCell>
                          <CTableDataCell>{p.employeeDepartment || "—"}</CTableDataCell>
                          <CTableDataCell>{monthLabel(p.month, p.year)}</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(p.grossSalary)}</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(p.totalDeductions)}</CTableDataCell>
                          <CTableDataCell className="text-end"><strong>{formatMoney(p.netSalary)}</strong></CTableDataCell>
                          <CTableDataCell>
                            <StatusBadge status={p.status} />
                          </CTableDataCell>
                          <CTableDataCell>
                            {/* View detail */}
                            <CButton
                              size="sm"
                              color="info"
                              variant="outline"
                              className="me-1"
                              title="View payslip"
                              onClick={() => viewDetail(p)}
                            >
                              <CIcon icon={cilSearch} />
                            </CButton>

                            {/* Update status — HR+, not yet PAID */}
                            {isHR && p.status !== "PAID" && (
                              <CButton
                                size="sm"
                                color="warning"
                                variant="outline"
                                className="me-1"
                                title="Update status"
                                onClick={() => openStatusUpdate(p)}
                              >
                                <CIcon icon={cilPencil} />
                              </CButton>
                            )}

                            {/* Delete — Admin+, DRAFT only */}
                            {isAdmin && p.status === "DRAFT" && (
                              <CButton
                                size="sm"
                                color="danger"
                                variant="outline"
                                title="Delete"
                                onClick={() => handleDelete(p)}
                              >
                                <CIcon icon={cilTrash} />
                              </CButton>
                            )}
                          </CTableDataCell>
                        </CTableRow>
                      ))
                    )}
                  </CTableBody>
                </CTable>
              </CardTable>

              {/* Pagination */}
              <div className="d-flex justify-content-between align-items-center mt-3">
                <CButton
                  color="secondary"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
                  Prev
                </CButton>
                <span>Page {page + 1}</span>
                <CButton
                  color="secondary"
                  disabled={(page + 1) * size >= total}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </CButton>
              </div>
            </>
          )}
        </CCardBody>
      </CCard>

      {/* ══════════════════════════════════════
          Generate Single Payroll Modal
      ══════════════════════════════════════ */}
      <CModal visible={showGenerate} onClose={() => setShowGenerate(false)}>
        <CModalHeader>
          <CModalTitle>Generate Payroll</CModalTitle>
        </CModalHeader>
        <CModalBody>
          {generateError && <CAlert color="danger">{generateError}</CAlert>}

          <div className="mb-3">
            <CFormLabel>Employee</CFormLabel>
            <CFormSelect
              value={genEmployeeId}
              onChange={(e) => setGenEmployeeId(e.target.value)}
            >
              <option value="">— Select employee —</option>
              {employees.map((emp) => (
                <option key={emp.id} value={emp.id}>
                  {emp.name}{emp.department ? ` (${emp.department})` : ""}
                </option>
              ))}
            </CFormSelect>
          </div>

          <CRow>
            <CCol xs={6}>
              <div className="mb-3">
                <CFormLabel>Month</CFormLabel>
                <CFormSelect
                  value={genMonth}
                  onChange={(e) => setGenMonth(e.target.value)}
                >
                  {MONTH_NAMES.map((m, i) => (
                    <option key={i + 1} value={String(i + 1)}>{m}</option>
                  ))}
                </CFormSelect>
              </div>
            </CCol>
            <CCol xs={6}>
              <div className="mb-3">
                <CFormLabel>Year</CFormLabel>
                <CFormInput
                  type="number"
                  min={2000}
                  max={2100}
                  value={genYear}
                  onChange={(e) => setGenYear(e.target.value)}
                />
              </div>
            </CCol>
          </CRow>

          <div>
            <CFormLabel>Remarks (optional)</CFormLabel>
            <CFormTextarea
              rows={2}
              value={genRemarks}
              onChange={(e) => setGenRemarks(e.target.value)}
              placeholder="Any notes..."
            />
          </div>
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={() => setShowGenerate(false)}>
            Cancel
          </CButton>
          <CButton color="success" disabled={generating} onClick={handleGenerate}>
            {generating ? "Generating..." : "Generate"}
          </CButton>
        </CModalFooter>
      </CModal>

      {/* ══════════════════════════════════════
          Bulk Generate Modal
      ══════════════════════════════════════ */}
      <CModal visible={showBulk} onClose={() => setShowBulk(false)}>
        <CModalHeader>
          <CModalTitle>Bulk Generate Payroll</CModalTitle>
        </CModalHeader>
        <CModalBody>
          {bulkError && <CAlert color="danger">{bulkError}</CAlert>}

          <p className="text-muted small mb-3">
            Generates payroll for <strong>all employees</strong> for the selected period.
            Employees who already have a payroll record for that month are skipped.
          </p>

          <CRow>
            <CCol xs={6}>
              <div className="mb-3">
                <CFormLabel>Month</CFormLabel>
                <CFormSelect
                  value={bulkMonth}
                  onChange={(e) => setBulkMonth(e.target.value)}
                >
                  {MONTH_NAMES.map((m, i) => (
                    <option key={i + 1} value={String(i + 1)}>{m}</option>
                  ))}
                </CFormSelect>
              </div>
            </CCol>
            <CCol xs={6}>
              <div className="mb-3">
                <CFormLabel>Year</CFormLabel>
                <CFormInput
                  type="number"
                  min={2000}
                  max={2100}
                  value={bulkYear}
                  onChange={(e) => setBulkYear(e.target.value)}
                />
              </div>
            </CCol>
          </CRow>

          <div>
            <CFormLabel>Remarks (optional)</CFormLabel>
            <CFormTextarea
              rows={2}
              value={bulkRemarks}
              onChange={(e) => setBulkRemarks(e.target.value)}
              placeholder="e.g. April 2025 payroll run"
            />
          </div>
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={() => setShowBulk(false)}>
            Cancel
          </CButton>
          <CButton color="info" disabled={bulking} onClick={handleBulkGenerate}>
            {bulking ? "Generating..." : "Run Bulk Generate"}
          </CButton>
        </CModalFooter>
      </CModal>

      {/* ══════════════════════════════════════
          Status Update Modal
      ══════════════════════════════════════ */}
      <CModal visible={Boolean(statusTarget)} onClose={() => setStatusTarget(null)}>
        <CModalHeader>
          <CModalTitle>Update Payroll Status</CModalTitle>
        </CModalHeader>
        <CModalBody>
          {statusError && <CAlert color="danger">{statusError}</CAlert>}

          {statusTarget?.status === "DRAFT" && (
            <PayslipWarnings key={statusTarget.id} payrollId={statusTarget.id} month={statusTarget.month} year={statusTarget.year} />
          )}

          {statusTarget && (
            <>
              <p>
                <strong>{statusTarget.employeeName}</strong> —{" "}
                {monthLabel(statusTarget.month, statusTarget.year)}
              </p>
              <p className="text-muted small">
                Current status:{" "}
                <StatusBadge status={statusTarget.status} />
              </p>

              <div className="mb-3">
                <CFormLabel>New Status</CFormLabel>
                <CFormSelect
                  value={newStatus}
                  onChange={(e) => setNewStatus(e.target.value)}
                >
                  {statusTarget.status === "DRAFT" && (
                    <option value="FINALIZED">Finalized</option>
                  )}
                  {statusTarget.status === "FINALIZED" && (
                    <option value="PAID">Paid</option>
                  )}
                </CFormSelect>
              </div>

              <div>
                <CFormLabel>Remarks (optional)</CFormLabel>
                <CFormTextarea
                  rows={2}
                  value={statusRemarks}
                  onChange={(e) => setStatusRemarks(e.target.value)}
                  placeholder="Reason for status change..."
                />
              </div>
            </>
          )}
        </CModalBody>
        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={() => setStatusTarget(null)}>
            Cancel
          </CButton>
          <CButton color="warning" disabled={updatingStatus} onClick={handleStatusUpdate}>
            {updatingStatus ? "Updating..." : "Update Status"}
          </CButton>
        </CModalFooter>
      </CModal>

      {/* ══════════════════════════════════════
          Payslip Detail Modal
      ══════════════════════════════════════ */}
      <CModal
        size="lg"
        visible={loadingDetail || Boolean(detail)}
        onClose={() => { setDetail(null); setLoadingDetail(false); }}
      >
        <CModalHeader>
          <CModalTitle>
            {detail
              ? `Payslip — ${detail.employeeName} — ${monthLabel(detail.month, detail.year)}`
              : "Loading payslip..."}
          </CModalTitle>
        </CModalHeader>

        <CModalBody>
          {loadingDetail && (
            <div className="text-center py-4">
              <CSpinner color="primary" />
            </div>
          )}

          {detail && (
            <>
              {/* Employee info */}
              <CRow className="mb-3 p-2 bg-body-tertiary rounded">
                <CCol xs={12} sm={6}>
                  <small className="text-muted">Employee</small>
                  <div><strong>{detail.employeeName}</strong></div>
                </CCol>
                <CCol xs={12} sm={6}>
                  <small className="text-muted">Department / Designation</small>
                  <div>{detail.employeeDepartment || "—"} / {detail.employeeDesignation || "—"}</div>
                </CCol>
                <CCol xs={12} sm={6} className="mt-2">
                  <small className="text-muted">Email</small>
                  <div>{detail.employeeEmail || "—"}</div>
                </CCol>
                <CCol xs={12} sm={6} className="mt-2">
                  <small className="text-muted">Pay Period</small>
                  <div>{monthLabel(detail.month, detail.year)}</div>
                </CCol>
              </CRow>

              {/* Attendance summary */}
              <CRow className="mb-3 text-center">
                <CCol xs={6} sm={3} className="mb-2">
                  <div className="border rounded p-2">
                    <div className="fs-5 fw-bold">{detail.workingDays}</div>
                    <small className="text-muted">Working Days</small>
                  </div>
                </CCol>
                <CCol xs={6} sm={3} className="mb-2">
                  <div className="border rounded p-2">
                    <div className="fs-5 fw-bold">{detail.presentDays}</div>
                    <small className="text-muted">Present Days</small>
                  </div>
                </CCol>
                <CCol xs={6} sm={3} className="mb-2">
                  <div className="border rounded p-2">
                    <div className="fs-5 fw-bold text-danger">{detail.unpaidLeaveDays}</div>
                    <small className="text-muted">Unpaid Leave</small>
                  </div>
                </CCol>
                <CCol xs={6} sm={3} className="mb-2">
                  <div className="border rounded p-2">
                    <div className="fs-5 fw-bold text-danger">{detail.absentDays ?? 0}</div>
                    <small className="text-muted">Absent Days</small>
                  </div>
                </CCol>
              </CRow>

              <CRow>
                {/* Earnings */}
                <CCol xs={12} sm={6} className="mb-3">
                  <div className="border rounded p-2 h-100">
                    <div className="fw-semibold mb-2 text-success">Earnings</div>
                    <CTable small borderless className="mb-0">
                      <CTableBody>
                        <CTableRow>
                          <CTableDataCell>Basic Salary</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.basicSalary)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>HRA (40%)</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.hra)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Transport (10%)</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.transportAllowance)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Medical (5%)</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.medicalAllowance)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow className="fw-bold border-top">
                          <CTableDataCell>Gross Salary</CTableDataCell>
                          <CTableDataCell className="text-end text-success">{formatMoney(detail.grossSalary)}</CTableDataCell>
                        </CTableRow>
                      </CTableBody>
                    </CTable>
                  </div>
                </CCol>

                {/* Deductions */}
                <CCol xs={12} sm={6} className="mb-3">
                  <div className="border rounded p-2 h-100">
                    <div className="fw-semibold mb-2 text-danger">Deductions</div>
                    <CTable small borderless className="mb-0">
                      <CTableBody>
                        <CTableRow>
                          <CTableDataCell>Provident Fund (12%)</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.pfDeduction)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Professional Tax</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.professionalTax)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Income Tax (5%)</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.incomeTax)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Unpaid Leave</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.unpaidLeaveDeduction)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow>
                          <CTableDataCell>Absent Days</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(detail.absentDeduction ?? 0)}</CTableDataCell>
                        </CTableRow>
                        <CTableRow className="fw-bold border-top">
                          <CTableDataCell>Total Deductions</CTableDataCell>
                          <CTableDataCell className="text-end text-danger">{formatMoney(detail.totalDeductions)}</CTableDataCell>
                        </CTableRow>
                      </CTableBody>
                    </CTable>
                  </div>
                </CCol>
              </CRow>

              {/* Net Pay */}
              <div className="d-flex justify-content-between align-items-center p-3 bg-primary text-white rounded mb-3">
                <span className="fs-5">Net Pay</span>
                <span className="fs-4 fw-bold">{formatMoney(detail.netSalary)}</span>
              </div>

              {/* Meta */}
              <div className="d-flex justify-content-between align-items-center flex-wrap gap-2">
                <div>
                  <small className="text-muted">Status: </small>
                  <StatusBadge status={detail.status} />
                </div>
                {detail.generatedByUsername && (
                  <small className="text-muted">Generated by: {detail.generatedByUsername}</small>
                )}
                {detail.remarks && (
                  <small className="text-muted">Remarks: {detail.remarks}</small>
                )}
              </div>

              {detail.status !== "DRAFT" && (
                <PayslipExplanation key={detail.id} payslipId={detail.id} />
              )}
            </>
          )}
        </CModalBody>

        <CModalFooter>
          {detail && (
            <PayslipDownloadButton payslipId={detail.id} month={detail.month} year={detail.year} />
          )}
          <CButton
            color="secondary"
            variant="outline"
            onClick={() => { setDetail(null); setLoadingDetail(false); }}
          >
            Close
          </CButton>
        </CModalFooter>
      </CModal>
    </>
  );
}
