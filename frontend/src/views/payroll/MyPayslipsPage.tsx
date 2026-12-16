import { useEffect, useState } from "react";
import API from "../../api/axios";
import {
  CAlert,
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CCol,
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
import { cilSearch } from "@coreui/icons";
import PayslipDownloadButton from "./PayslipDownloadButton";
import PayslipExplanation from "./PayslipExplanation";
import StatusBadge from "../../components/StatusBadge";
import { formatMoney } from "../../utils/format";
import CardTable from "../../components/CardTable";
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

// ─────────────────────────────────────────────
// Component
// ─────────────────────────────────────────────

export default function MyPayslipsPage() {
  const [payslips, setPayslips]   = useState<PayrollSummary[]>([]);
  const [page, setPage]           = useState(0);
  const [total, setTotal]         = useState(0);
  const [loading, setLoading]     = useState(true);
  const [error, setError]         = useState("");

  const [detail, setDetail]             = useState<PayrollDetail | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [detailError, setDetailError]   = useState("");

  const size = 10;

  // The spinner is switched on when the page changes (goToPage), not inside the effect,
  // which only reacts to the response. `loading` starts true for the first load.
  useEffect(() => {
    let cancelled = false; // ignore a response that arrives after the page changed again

    API.get("/payroll/my", { params: { page, size } })
      .then((res) => {
        if (cancelled) return;
        setError("");
        setPayslips(res.data.content);
        setTotal(res.data.totalElements);
      })
      .catch(() => {
        if (!cancelled) setError("Failed to load your payslips");
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => { cancelled = true; };
  }, [page]);

  const goToPage = (next: number) => {
    setLoading(true);
    setPage(next);
  };

  const viewDetail = (payslip: PayrollSummary) => {
    setDetailError("");
    setLoadingDetail(true);
    setDetail(null);

    API.get(`/payroll/${payslip.id}`)
      .then((res) => setDetail(res.data))
      .catch(() => setDetailError("Failed to load payslip detail"))
      .finally(() => setLoadingDetail(false));
  };

  const closeDetail = () => {
    setDetail(null);
    setLoadingDetail(false);
    setDetailError("");
  };

  return (
    <>
      <CCard>
        <CCardHeader className="d-flex align-items-center justify-content-between">
          <strong>My Payslips</strong>
          <span className="text-muted small">Total: {total}</span>
        </CCardHeader>

        <CCardBody>
          {error && <CAlert color="danger" dismissible onClose={() => setError("")}>{error}</CAlert>}

          {loading ? (
            <TableSkeleton />
          ) : (
            <>
              <CardTable>
                <CTable hover bordered responsive>
                  <CTableHead>
                    <CTableRow>
                      <CTableHeaderCell>Period</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Gross</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Deductions</CTableHeaderCell>
                      <CTableHeaderCell className="text-end">Net Pay</CTableHeaderCell>
                      <CTableHeaderCell>Status</CTableHeaderCell>
                      <CTableHeaderCell>View</CTableHeaderCell>
                    </CTableRow>
                  </CTableHead>

                  <CTableBody>
                    {payslips.length === 0 ? (
                      <CTableRow>
                        <CTableDataCell colSpan={6}>
<EmptyState title="No payslips found" />
</CTableDataCell>
                      </CTableRow>
                    ) : (
                      payslips.map((p) => (
                        <CTableRow key={p.id}>
                          <CTableDataCell>{monthLabel(p.month, p.year)}</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(p.grossSalary)}</CTableDataCell>
                          <CTableDataCell className="text-end">{formatMoney(p.totalDeductions)}</CTableDataCell>
                          <CTableDataCell className="text-end"><strong>{formatMoney(p.netSalary)}</strong></CTableDataCell>
                          <CTableDataCell>
                            <StatusBadge status={p.status} />
                          </CTableDataCell>
                          <CTableDataCell>
                            <CButton
                              size="sm"
                              color="primary"
                              variant="outline"
                              title="View payslip"
                              onClick={() => viewDetail(p)}
                            >
                              <CIcon icon={cilSearch} />
                            </CButton>
                          </CTableDataCell>
                        </CTableRow>
                      ))
                    )}
                  </CTableBody>
                </CTable>
              </CardTable>

              <div className="d-flex justify-content-between align-items-center mt-3">
                <CButton
                  color="secondary"
                  disabled={page === 0}
                  onClick={() => goToPage(page - 1)}
                >
                  Prev
                </CButton>
                <span>Page {page + 1}</span>
                <CButton
                  color="secondary"
                  disabled={(page + 1) * size >= total}
                  onClick={() => goToPage(page + 1)}
                >
                  Next
                </CButton>
              </div>
            </>
          )}
        </CCardBody>
      </CCard>

      {/* ══════════════════════════════════════
          Payslip Detail Modal
      ══════════════════════════════════════ */}
      <CModal
        size="lg"
        visible={loadingDetail || Boolean(detail) || Boolean(detailError)}
        onClose={closeDetail}
      >
        <CModalHeader>
          <CModalTitle>
            {detail
              ? `Payslip — ${monthLabel(detail.month, detail.year)}`
              : "Loading..."}
          </CModalTitle>
        </CModalHeader>

        <CModalBody>
          {loadingDetail && (
            <div className="text-center py-4">
              <CSpinner color="primary" />
            </div>
          )}

          {detailError && <CAlert color="danger">{detailError}</CAlert>}

          {detail && (
            <>
              {/* Employee info */}
              <CRow className="mb-3 p-2 bg-body-tertiary rounded">
                <CCol xs={12} sm={6}>
                  <small className="text-muted">Name</small>
                  <div><strong>{detail.employeeName}</strong></div>
                </CCol>
                <CCol xs={12} sm={6}>
                  <small className="text-muted">Designation</small>
                  <div>{detail.employeeDesignation || "—"}</div>
                </CCol>
                <CCol xs={12} sm={6} className="mt-2">
                  <small className="text-muted">Department</small>
                  <div>{detail.employeeDepartment || "—"}</div>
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
                {detail.remarks && (
                  <small className="text-muted">Note: {detail.remarks}</small>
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
          <CButton color="secondary" variant="outline" onClick={closeDetail}>
            Close
          </CButton>
        </CModalFooter>
      </CModal>
    </>
  );
}
