import { useEffect, useState } from "react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import {
  CAlert,
  CBadge,
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CCol,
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
import { cilCheckCircle, cilXCircle } from "@coreui/icons";

// ─────────────────────────────────────────────
// Types
// ─────────────────────────────────────────────

type LeaveStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";
type LeaveType   = "ANNUAL" | "SICK" | "CASUAL" | "MATERNITY" | "UNPAID";

interface LeaveRecord {
  id: number;
  employeeId: number;
  employeeName: string;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  reason: string;
  status: LeaveStatus;
  appliedAt: string;
  reviewedByUsername?: string;
  reviewedAt?: string;
  reviewRemarks?: string;
}

type ReviewAction = "approve" | "reject";

// ─────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────

const LEAVE_TYPE_LABELS: Record<LeaveType, string> = {
  ANNUAL:    "Annual",
  SICK:      "Sick",
  CASUAL:    "Casual",
  MATERNITY: "Maternity",
  UNPAID:    "Unpaid",
};

const STATUS_OPTIONS: { value: string; label: string }[] = [
  { value: "",          label: "All Statuses" },
  { value: "PENDING",   label: "Pending" },
  { value: "APPROVED",  label: "Approved" },
  { value: "REJECTED",  label: "Rejected" },
  { value: "CANCELLED", label: "Cancelled" },
];

function statusColor(status: LeaveStatus): string {
  switch (status) {
    case "APPROVED":  return "success";
    case "REJECTED":  return "danger";
    case "CANCELLED": return "secondary";
    default:          return "warning";
  }
}

function countDays(start: string, end: string): number {
  const msPerDay = 1000 * 60 * 60 * 24;
  return Math.round((new Date(end).getTime() - new Date(start).getTime()) / msPerDay) + 1;
}

function fmtDate(iso: string): string {
  return new Date(iso).toLocaleDateString("en-GB", {
    day: "2-digit", month: "short", year: "numeric",
  });
}

// ─────────────────────────────────────────────
// Component
// ─────────────────────────────────────────────

export default function LeavePage() {
  const [leaves,  setLeaves]  = useState<LeaveRecord[]>([]);
  const [page,    setPage]    = useState(0);
  const [total,   setTotal]   = useState(0);
  const [loading, setLoading] = useState(true);
  const [error,   setError]   = useState("");
  const [success, setSuccess] = useState("");

  // ── Status filter ────────────────────────────
  const [filterStatus,        setFilterStatus]        = useState("");
  const [appliedFilterStatus, setAppliedFilterStatus] = useState("");

  // ── Review modal ─────────────────────────────
  const [reviewTarget,  setReviewTarget]  = useState<LeaveRecord | null>(null);
  const [reviewAction,  setReviewAction]  = useState<ReviewAction>("approve");
  const [remarks,       setRemarks]       = useState("");
  const [reviewing,     setReviewing]     = useState(false);
  const [reviewError,   setReviewError]   = useState("");

  const size = 10;

  // ── Load ─────────────────────────────────────

  const loadLeaves = (statusFilter = appliedFilterStatus) => {
    setLoading(true);
    setError("");

    const params: Record<string, string | number> = {
      page,
      size,
      sortBy: "appliedAt",
    };

    // Status filtering is done client-side from the full page result
    // since the backend returns all leaves paginated.
    // A future enhancement can pass status as a query param to the backend.

    API.get("/leaves", { params })
      .then((res) => {
        const all: LeaveRecord[] = res.data.content;
        const filtered = statusFilter
          ? all.filter((l) => l.status === statusFilter)
          : all;
        setLeaves(filtered);
        setTotal(res.data.totalElements);
      })
      .catch(() => setError("Failed to load leave requests"))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadLeaves(); }, [page]);

  // ── Filter ────────────────────────────────────

  const applyFilter = () => {
    setAppliedFilterStatus(filterStatus);
    setPage(0);
    loadLeaves(filterStatus);
  };

  const clearFilter = () => {
    setFilterStatus("");
    setAppliedFilterStatus("");
    setPage(0);
    loadLeaves("");
  };

  // ── Open review modal ─────────────────────────

  const openReview = (leave: LeaveRecord, action: ReviewAction) => {
    setReviewError("");
    setRemarks("");
    setReviewTarget(leave);
    setReviewAction(action);
  };

  const handleReview = async () => {
    if (!reviewTarget) return;

    setReviewing(true);
    setReviewError("");

    try {
      await API.put(`/leaves/${reviewTarget.id}/${reviewAction}`, {
        remarks: remarks.trim() || undefined,
      });
      setSuccess(
        `Leave #${reviewTarget.id} (${reviewTarget.employeeName}) ${
          reviewAction === "approve" ? "approved" : "rejected"
        } successfully`
      );
      setReviewTarget(null);
      loadLeaves();
    } catch (err) {
      setReviewError(
        getApiErrorMessage(err, `Failed to ${reviewAction} leave request`)
      );
    } finally {
      setReviewing(false);
    }
  };

  // ─────────────────────────────────────────────
  // Render
  // ─────────────────────────────────────────────

  return (
    <>
      <CCard>
        <CCardHeader className="d-flex align-items-center justify-content-between">
          <strong>Leave Management</strong>
          <span className="text-muted small">Total Records: {total}</span>
        </CCardHeader>

        <CCardBody>
          {success && (
            <CAlert color="success" dismissible onClose={() => setSuccess("")}>
              {success}
            </CAlert>
          )}
          {error && (
            <CAlert color="danger" dismissible onClose={() => setError("")}>
              {error}
            </CAlert>
          )}

          {/* ── Status filter ── */}
          <CRow className="mb-3 g-2 align-items-end">
            <CCol xs={12} sm={4} md={3}>
              <CFormLabel className="mb-1">Status</CFormLabel>
              <CFormSelect
                value={filterStatus}
                onChange={(e) => setFilterStatus(e.target.value)}
              >
                {STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </CFormSelect>
            </CCol>
            <CCol xs="auto">
              <CButton color="primary" onClick={applyFilter}>
                Apply
              </CButton>
            </CCol>
            <CCol xs="auto">
              <CButton color="secondary" variant="outline" onClick={clearFilter}>
                Clear
              </CButton>
            </CCol>
          </CRow>

          {/* ── Table ── */}
          {loading ? (
            <div className="text-center py-4">
              <CSpinner color="primary" />
            </div>
          ) : (
            <>
              <CTable hover bordered responsive>
                <CTableHead>
                  <CTableRow>
                    <CTableHeaderCell>#</CTableHeaderCell>
                    <CTableHeaderCell>Employee</CTableHeaderCell>
                    <CTableHeaderCell>Type</CTableHeaderCell>
                    <CTableHeaderCell>From</CTableHeaderCell>
                    <CTableHeaderCell>To</CTableHeaderCell>
                    <CTableHeaderCell>Days</CTableHeaderCell>
                    <CTableHeaderCell>Status</CTableHeaderCell>
                    <CTableHeaderCell>Applied At</CTableHeaderCell>
                    <CTableHeaderCell>Reviewed By</CTableHeaderCell>
                    <CTableHeaderCell>Remarks</CTableHeaderCell>
                    <CTableHeaderCell>Actions</CTableHeaderCell>
                  </CTableRow>
                </CTableHead>

                <CTableBody>
                  {leaves.length === 0 ? (
                    <CTableRow>
                      <CTableDataCell
                        colSpan={11}
                        className="text-center text-muted py-4"
                      >
                        No leave requests found
                      </CTableDataCell>
                    </CTableRow>
                  ) : (
                    leaves.map((leave) => (
                      <CTableRow key={leave.id}>
                        <CTableDataCell>{leave.id}</CTableDataCell>
                        <CTableDataCell>{leave.employeeName}</CTableDataCell>
                        <CTableDataCell>
                          {LEAVE_TYPE_LABELS[leave.leaveType]}
                        </CTableDataCell>
                        <CTableDataCell>{fmtDate(leave.startDate)}</CTableDataCell>
                        <CTableDataCell>{fmtDate(leave.endDate)}</CTableDataCell>
                        <CTableDataCell>
                          {countDays(leave.startDate, leave.endDate)}
                        </CTableDataCell>
                        <CTableDataCell>
                          <CBadge color={statusColor(leave.status)}>
                            {leave.status}
                          </CBadge>
                        </CTableDataCell>
                        <CTableDataCell>{fmtDate(leave.appliedAt)}</CTableDataCell>
                        <CTableDataCell className="text-muted small">
                          {leave.reviewedByUsername || "—"}
                        </CTableDataCell>
                        <CTableDataCell
                          className="text-muted small"
                          style={{ maxWidth: 150, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}
                          title={leave.reviewRemarks}
                        >
                          {leave.reviewRemarks || "—"}
                        </CTableDataCell>
                        <CTableDataCell>
                          {leave.status === "PENDING" && (
                            <div className="d-flex gap-1">
                              <CButton
                                size="sm"
                                color="success"
                                variant="outline"
                                title="Approve"
                                onClick={() => openReview(leave, "approve")}
                              >
                                <CIcon icon={cilCheckCircle} />
                              </CButton>
                              <CButton
                                size="sm"
                                color="danger"
                                variant="outline"
                                title="Reject"
                                onClick={() => openReview(leave, "reject")}
                              >
                                <CIcon icon={cilXCircle} />
                              </CButton>
                            </div>
                          )}
                        </CTableDataCell>
                      </CTableRow>
                    ))
                  )}
                </CTableBody>
              </CTable>

              {/* Pagination */}
              <div className="d-flex justify-content-between align-items-center mt-3">
                <CButton
                  color="secondary"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
                  Prev
                </CButton>
                <span className="text-muted small">
                  Page {page + 1} &nbsp;·&nbsp; {total} record{total !== 1 ? "s" : ""}
                </span>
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
          Approve / Reject Modal
      ══════════════════════════════════════ */}
      <CModal
        visible={Boolean(reviewTarget)}
        onClose={() => setReviewTarget(null)}
      >
        <CModalHeader>
          <CModalTitle>
            {reviewAction === "approve" ? "Approve Leave" : "Reject Leave"}
          </CModalTitle>
        </CModalHeader>

        <CModalBody>
          {reviewError && <CAlert color="danger">{reviewError}</CAlert>}

          {reviewTarget && (
            <>
              <p className="mb-1">
                <strong>{reviewTarget.employeeName}</strong>
              </p>
              <p className="text-muted small mb-3">
                {LEAVE_TYPE_LABELS[reviewTarget.leaveType]} &nbsp;·&nbsp;
                {fmtDate(reviewTarget.startDate)} → {fmtDate(reviewTarget.endDate)} &nbsp;·&nbsp;
                {countDays(reviewTarget.startDate, reviewTarget.endDate)} day
                {countDays(reviewTarget.startDate, reviewTarget.endDate) !== 1 ? "s" : ""}
              </p>
              <p className="text-muted small border-start ps-2 mb-3">
                {reviewTarget.reason}
              </p>

              <div>
                <CFormLabel>
                  Remarks{" "}
                  <span className="text-muted small">(optional)</span>
                </CFormLabel>
                <CFormTextarea
                  rows={3}
                  maxLength={500}
                  placeholder={
                    reviewAction === "approve"
                      ? "Any notes for the employee..."
                      : "Reason for rejection..."
                  }
                  value={remarks}
                  onChange={(e) => setRemarks(e.target.value)}
                />
                <small className="text-muted">{remarks.length} / 500</small>
              </div>
            </>
          )}
        </CModalBody>

        <CModalFooter>
          <CButton
            color="secondary"
            variant="outline"
            onClick={() => setReviewTarget(null)}
          >
            Cancel
          </CButton>
          <CButton
            color={reviewAction === "approve" ? "success" : "danger"}
            disabled={reviewing}
            onClick={handleReview}
          >
            {reviewing
              ? reviewAction === "approve"
                ? "Approving..."
                : "Rejecting..."
              : reviewAction === "approve"
              ? "Confirm Approve"
              : "Confirm Reject"}
          </CButton>
        </CModalFooter>
      </CModal>
    </>
  );
}
