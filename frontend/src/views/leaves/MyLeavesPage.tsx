import { useEffect, useState } from "react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import {
  CAlert,
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CFormLabel,
  CFormSelect,
  CFormTextarea,
  CFormInput,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from "@coreui/react";
import StatusBadge from "../../components/StatusBadge";
import { formatDate } from "../../utils/format";
import CardTable from "../../components/CardTable";
import { useToast } from "../../components/toast-context";
import TableSkeleton from "../../components/TableSkeleton";
import EmptyState from "../../components/EmptyState";
import LeaveDraftBox, { type LeaveDraft } from "./LeaveDraftBox";

// ─────────────────────────────────────────────
// Types
// ─────────────────────────────────────────────

type LeaveStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";
type LeaveType   = "ANNUAL" | "SICK" | "CASUAL" | "MATERNITY" | "UNPAID";

interface LeaveRecord {
  id: number;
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

interface ApplyForm {
  leaveType: LeaveType | "";
  startDate: string;
  endDate: string;
  reason: string;
}

// ─────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────

const LEAVE_TYPE_LABELS: Record<LeaveType, string> = {
  ANNUAL:    "Annual Leave",
  SICK:      "Sick Leave",
  CASUAL:    "Casual Leave",
  MATERNITY: "Maternity Leave",
  UNPAID:    "Unpaid Leave",
};

function countDays(start: string, end: string): number {
  const msPerDay = 1000 * 60 * 60 * 24;
  return Math.round((new Date(end).getTime() - new Date(start).getTime()) / msPerDay) + 1;
}

const emptyForm: ApplyForm = {
  leaveType: "",
  startDate: "",
  endDate:   "",
  reason:    "",
};

// ─────────────────────────────────────────────
// Component
// ─────────────────────────────────────────────

export default function MyLeavesPage() {
  const [leaves,  setLeaves]  = useState<LeaveRecord[]>([]);
  const [page,    setPage]    = useState(0);
  const [total,   setTotal]   = useState(0);
  const [loading, setLoading] = useState(true);
  const [error,   setError]   = useState("");
  const toast = useToast();

  // ── Apply modal ──────────────────────────────
  const [showApply,  setShowApply]  = useState(false);
  const [form,       setForm]       = useState<ApplyForm>(emptyForm);
  const [applying,   setApplying]   = useState(false);
  const [applyError, setApplyError] = useState("");

  // ── Cancel ───────────────────────────────────
  const [cancellingId, setCancellingId] = useState<number | null>(null);

  const size = 10;

  // ── Load ─────────────────────────────────────

  const loadLeaves = () => {
    setLoading(true);
    setError("");

    API.get("/leaves/my", { params: { page, size, sortBy: "appliedAt" } })
      .then((res) => {
        setLeaves(res.data.content);
        setTotal(res.data.totalElements);
      })
      .catch(() => setError("Failed to load your leave requests"))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadLeaves(); }, [page]);

  // ── Apply ─────────────────────────────────────

  const openApply = () => {
    setApplyError("");
    setForm(emptyForm);
    setShowApply(true);
  };

  // A draft only fills the form; the employee checks it and submits.
  const applyDraft = (draft: LeaveDraft) => {
    setApplyError("");
    setForm((f) => ({
      leaveType: draft.leaveType ?? f.leaveType,
      startDate: draft.startDate,
      endDate:   draft.endDate,
      reason:    draft.reason,
    }));
  };

  const handleApply = async () => {
    if (!form.leaveType) { setApplyError("Please select a leave type"); return; }
    if (!form.startDate)  { setApplyError("Start date is required"); return; }
    if (!form.endDate)    { setApplyError("End date is required"); return; }
    if (!form.reason.trim()) { setApplyError("Reason is required"); return; }
    if (form.endDate < form.startDate) {
      setApplyError("End date cannot be before start date");
      return;
    }

    setApplying(true);
    setApplyError("");

    try {
      await API.post("/leaves", {
        leaveType: form.leaveType,
        startDate: form.startDate,
        endDate:   form.endDate,
        reason:    form.reason.trim(),
      });
      toast.success("Leave request submitted successfully");
      setShowApply(false);
      setPage(0);
      loadLeaves();
    } catch (err) {
      setApplyError(getApiErrorMessage(err, "Failed to submit leave request"));
    } finally {
      setApplying(false);
    }
  };

  // ── Cancel ────────────────────────────────────

  const handleCancel = async (leave: LeaveRecord) => {
    if (!window.confirm("Cancel this leave request?")) return;

    setCancellingId(leave.id);
    setError("");

    try {
      await API.put(`/leaves/${leave.id}/cancel`);
      toast.success("Leave request cancelled");
      loadLeaves();
    } catch (err) {
      setError(getApiErrorMessage(err, "Failed to cancel leave request"));
    } finally {
      setCancellingId(null);
    }
  };

  // ─────────────────────────────────────────────
  // Render
  // ─────────────────────────────────────────────

  return (
    <>
      <CCard>
        <CCardHeader className="d-flex align-items-center justify-content-between">
          <strong>My Leave Requests</strong>
          <CButton color="primary" size="sm" onClick={openApply}>
            + Apply Leave
          </CButton>
        </CCardHeader>

        <CCardBody>
          {error && (
            <CAlert color="danger" dismissible onClose={() => setError("")}>
              {error}
            </CAlert>
          )}

          {loading ? (
            <TableSkeleton />
          ) : (
            <>
              <CardTable>
                <CTable hover bordered responsive>
                  <CTableHead>
                    <CTableRow>
                      <CTableHeaderCell>Type</CTableHeaderCell>
                      <CTableHeaderCell>From</CTableHeaderCell>
                      <CTableHeaderCell>To</CTableHeaderCell>
                      <CTableHeaderCell>Days</CTableHeaderCell>
                      <CTableHeaderCell>Reason</CTableHeaderCell>
                      <CTableHeaderCell>Status</CTableHeaderCell>
                      <CTableHeaderCell>Applied At</CTableHeaderCell>
                      <CTableHeaderCell>Remarks</CTableHeaderCell>
                      <CTableHeaderCell>Action</CTableHeaderCell>
                    </CTableRow>
                  </CTableHead>

                  <CTableBody>
                    {leaves.length === 0 ? (
                      <CTableRow>
                        <CTableDataCell colSpan={9}>
<EmptyState title="No leave requests found" />
</CTableDataCell>
                      </CTableRow>
                    ) : (
                      leaves.map((leave) => (
                        <CTableRow key={leave.id}>
                          <CTableDataCell>
                            {LEAVE_TYPE_LABELS[leave.leaveType]}
                          </CTableDataCell>
                          <CTableDataCell>{formatDate(leave.startDate)}</CTableDataCell>
                          <CTableDataCell>{formatDate(leave.endDate)}</CTableDataCell>
                          <CTableDataCell>
                            {countDays(leave.startDate, leave.endDate)}
                          </CTableDataCell>
                          <CTableDataCell
                            style={{ maxWidth: 200, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}
                            title={leave.reason}
                          >
                            {leave.reason}
                          </CTableDataCell>
                          <CTableDataCell>
                            <StatusBadge status={leave.status} />
                          </CTableDataCell>
                          <CTableDataCell>{formatDate(leave.appliedAt)}</CTableDataCell>
                          <CTableDataCell className="text-muted small">
                            {leave.reviewRemarks || "—"}
                          </CTableDataCell>
                          <CTableDataCell>
                            {leave.status === "PENDING" && (
                              <CButton
                                size="sm"
                                color="danger"
                                variant="outline"
                                disabled={cancellingId === leave.id}
                                onClick={() => handleCancel(leave)}
                              >
                                {cancellingId === leave.id ? "Cancelling..." : "Cancel"}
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
          Apply Leave Modal
      ══════════════════════════════════════ */}
      <CModal visible={showApply} onClose={() => setShowApply(false)}>
        <CModalHeader>
          <CModalTitle>Apply for Leave</CModalTitle>
        </CModalHeader>

        <CModalBody>
          {applyError && <CAlert color="danger">{applyError}</CAlert>}

          <LeaveDraftBox onDraft={applyDraft} />

          <div className="mb-3">
            <CFormLabel>Leave Type</CFormLabel>
            <CFormSelect
              value={form.leaveType}
              onChange={(e) => setForm((f) => ({ ...f, leaveType: e.target.value as LeaveType }))}
            >
              <option value="">— Select type —</option>
              {(Object.keys(LEAVE_TYPE_LABELS) as LeaveType[]).map((type) => (
                <option key={type} value={type}>
                  {LEAVE_TYPE_LABELS[type]}
                </option>
              ))}
            </CFormSelect>
          </div>

          <div className="mb-3">
            <CFormLabel>Start Date</CFormLabel>
            <CFormInput
              type="date"
              value={form.startDate}
              onChange={(e) => setForm((f) => ({ ...f, startDate: e.target.value }))}
            />
          </div>

          <div className="mb-3">
            <CFormLabel>End Date</CFormLabel>
            <CFormInput
              type="date"
              value={form.endDate}
              min={form.startDate}
              onChange={(e) => setForm((f) => ({ ...f, endDate: e.target.value }))}
            />
          </div>

          <div>
            <CFormLabel>Reason</CFormLabel>
            <CFormTextarea
              rows={3}
              maxLength={500}
              placeholder="Briefly describe the reason for leave..."
              value={form.reason}
              onChange={(e) => setForm((f) => ({ ...f, reason: e.target.value }))}
            />
            <small className="text-muted">{form.reason.length} / 500</small>
          </div>
        </CModalBody>

        <CModalFooter>
          <CButton color="secondary" variant="outline" onClick={() => setShowApply(false)}>
            Cancel
          </CButton>
          <CButton color="primary" disabled={applying} onClick={handleApply}>
            {applying ? "Submitting..." : "Submit Request"}
          </CButton>
        </CModalFooter>
      </CModal>
    </>
  );
}
