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
  CTabs,
  CTab,
  CTabContent,
  CTabList,
  CTabPanel,
} from "@coreui/react";
import PersonName from "../../components/Avatar";
import StatusBadge from "../../components/StatusBadge";
import { formatDate } from "../../utils/format";
import CardTable from "../../components/CardTable";

// ── Types ────────────────────────────────────────────────────────────────────

type AttendanceStatus = "PRESENT" | "ABSENT" | "HALF_DAY" | "ON_LEAVE" | "HOLIDAY";

interface AttendanceRecord {
  id: number;
  employeeId: number;
  employeeName: string;
  attendanceDate: string;
  checkInTime: string | null;
  checkOutTime: string | null;
  hoursWorked: number | null;
  status: AttendanceStatus;
  notes: string | null;
  recordedByUsername: string | null;
}

interface AttendanceSummary {
  employeeId: number;
  employeeName: string;
  year: number;
  month: number;
  totalWorkingDays: number;
  presentDays: number;
  absentDays: number;
  halfDays: number;
  onLeaveDays: number;
  holidayDays: number;
  totalHoursWorked: number;
}

interface OverrideForm {
  attendanceDate: string;
  checkInTime: string;
  checkOutTime: string;
  status: AttendanceStatus | "";
  notes: string;
}

const emptyOverrideForm: OverrideForm = {
  attendanceDate: "",
  checkInTime: "",
  checkOutTime: "",
  status: "",
  notes: "",
};

// ── Helpers ──────────────────────────────────────────────────────────────────

const today = () => new Date().toISOString().split("T")[0];
// Local calendar date (en-CA formats as YYYY-MM-DD), so "yesterday" matches the user's own day.
const yesterday = () => {
  const d = new Date();
  d.setDate(d.getDate() - 1);
  return d.toLocaleDateString("en-CA");
};
const thisYear  = () => new Date().getFullYear();
const thisMonth = () => new Date().getMonth() + 1;

const fmt = (t: string | null) => (t ? t.slice(0, 5) : "—");

// ── Component ─────────────────────────────────────────────────────────────────

export default function AttendancePage() {
  const role = getRole();
  const isHR = role === "HR_MANAGER" || role === "ADMIN" || role === "SUPER_ADMIN";

  // ── My Attendance state ──────────────────────────────────────────────────
  const [myRecords, setMyRecords]     = useState<AttendanceRecord[]>([]);
  const [myPage, setMyPage]           = useState(0);
  const [myTotal, setMyTotal]         = useState(0);
  const [myLoading, setMyLoading]     = useState(false);
  const [myFromDate, setMyFromDate]   = useState("");
  const [myToDate, setMyToDate]       = useState("");
  const [myStatus, setMyStatus]       = useState<AttendanceStatus | "">("");

  // ── Today's record ───────────────────────────────────────────────────────
  const [todayRecord, setTodayRecord] = useState<AttendanceRecord | null | undefined>(undefined);
  const [actionLoading, setActionLoading] = useState(false);

  // ── Summary state ────────────────────────────────────────────────────────
  const [summary, setSummary]         = useState<AttendanceSummary | null>(null);
  const [summaryYear, setSummaryYear] = useState(thisYear());
  const [summaryMonth, setSummaryMonth] = useState(thisMonth());
  const [summaryLoading, setSummaryLoading] = useState(false);

  // ── HR: All attendance state ─────────────────────────────────────────────
  const [allRecords, setAllRecords]   = useState<AttendanceRecord[]>([]);
  const [allPage, setAllPage]         = useState(0);
  const [allTotal, setAllTotal]       = useState(0);
  const [allLoading, setAllLoading]   = useState(false);
  const [allFromDate, setAllFromDate] = useState("");
  const [allToDate, setAllToDate]     = useState("");

  // ── HR: Override modal ───────────────────────────────────────────────────
  const [overrideEmpId, setOverrideEmpId]   = useState("");
  const [overrideForm, setOverrideForm]     = useState<OverrideForm>(emptyOverrideForm);
  const [overrideTarget, setOverrideTarget] = useState<AttendanceRecord | null>(null);
  const [showOverride, setShowOverride]     = useState(false);
  const [overrideSaving, setOverrideSaving] = useState(false);

  // HR: record absence for a finished day nobody checked in on (the same job runs every night)
  const [markDate, setMarkDate]       = useState(yesterday());
  const [markLoading, setMarkLoading] = useState(false);

  // ── Shared ───────────────────────────────────────────────────────────────
  const [error, setError]     = useState("");
  const [success, setSuccess] = useState("");

  const pageSize = 8;

  // ── Load today's record ──────────────────────────────────────────────────

  const loadTodayRecord = () => {
    API.get("/attendance/my", {
      params: { from: today(), to: today(), size: 1, page: 0 },
    })
      .then((res) => {
        setTodayRecord(res.data.content[0] ?? null);
      })
      .catch(() => setTodayRecord(null));
  };

  useEffect(() => {
    loadTodayRecord();
  }, []);

  // ── Load my attendance ────────────────────────────────────────────────────

  const loadMyAttendance = () => {
    setMyLoading(true);
    const params: Record<string, unknown> = { page: myPage, size: pageSize };
    if (myFromDate) params.from = myFromDate;
    if (myToDate)   params.to   = myToDate;
    if (myStatus)   params.status = myStatus;

    API.get("/attendance/my", { params })
      .then((res) => {
        setMyRecords(res.data.content);
        setMyTotal(res.data.totalElements);
      })
      .catch(() => setError("Failed to load attendance records"))
      .finally(() => setMyLoading(false));
  };

  useEffect(() => {
    loadMyAttendance();
  }, [myPage]);

  // ── Load summary ──────────────────────────────────────────────────────────

  const loadSummary = () => {
    setSummaryLoading(true);
    API.get("/attendance/my/summary", {
      params: { year: summaryYear, month: summaryMonth },
    })
      .then((res) => setSummary(res.data))
      .catch((err) => setError(getApiErrorMessage(err, "Failed to load summary")))
      .finally(() => setSummaryLoading(false));
  };

  useEffect(() => {
    loadSummary();
  }, [summaryYear, summaryMonth]);

  // ── Load all attendance (HR) ──────────────────────────────────────────────

  const loadAllAttendance = () => {
    if (!isHR) return;
    setAllLoading(true);
    const params: Record<string, unknown> = { page: allPage, size: pageSize };
    if (allFromDate) params.from = allFromDate;
    if (allToDate)   params.to   = allToDate;

    API.get("/attendance", { params })
      .then((res) => {
        setAllRecords(res.data.content);
        setAllTotal(res.data.totalElements);
      })
      .catch(() => setError("Failed to load all attendance"))
      .finally(() => setAllLoading(false));
  };

  useEffect(() => {
    if (isHR) loadAllAttendance();
  }, [allPage]);

  // ── Check In ──────────────────────────────────────────────────────────────

  const handleCheckIn = async () => {
    setActionLoading(true);
    setError("");
    setSuccess("");
    try {
      const res = await API.post("/attendance/check-in");
      setTodayRecord(res.data);
      setSuccess("Checked in successfully at " + fmt(res.data.checkInTime));
      loadMyAttendance();
    } catch (err) {
      setError(getApiErrorMessage(err, "Check-in failed"));
    } finally {
      setActionLoading(false);
    }
  };

  // ── Check Out ─────────────────────────────────────────────────────────────

  const handleCheckOut = async () => {
    setActionLoading(true);
    setError("");
    setSuccess("");
    try {
      const res = await API.put("/attendance/check-out");
      setTodayRecord(res.data);
      setSuccess(
        `Checked out at ${fmt(res.data.checkOutTime)} — ${res.data.hoursWorked}h worked`
      );
      loadMyAttendance();
      loadSummary();
    } catch (err) {
      setError(getApiErrorMessage(err, "Check-out failed"));
    } finally {
      setActionLoading(false);
    }
  };

  // ── HR Override ───────────────────────────────────────────────────────────

  const openOverrideNew = () => {
    setOverrideTarget(null);
    setOverrideForm(emptyOverrideForm);
    setShowOverride(true);
  };

  const openOverrideEdit = (record: AttendanceRecord) => {
    setOverrideTarget(record);
    setOverrideForm({
      attendanceDate: record.attendanceDate,
      checkInTime:    record.checkInTime?.slice(0, 5) ?? "",
      checkOutTime:   record.checkOutTime?.slice(0, 5) ?? "",
      status:         record.status,
      notes:          record.notes ?? "",
    });
    setOverrideEmpId(String(record.employeeId));
    setShowOverride(true);
  };

  const handleMarkAbsent = async () => {
    setMarkLoading(true);
    setError("");
    setSuccess("");

    try {
      const res = await API.post("/attendance/mark-absent", null, { params: { date: markDate } });
      const { markedAbsent, markedOnLeave } = res.data;
      setSuccess(
        markedAbsent + markedOnLeave === 0
          ? `Nothing to mark for ${formatDate(markDate)}: everyone already has a record, or it was not a working day.`
          : `${formatDate(markDate)}: ${markedAbsent} marked absent, ${markedOnLeave} marked on leave.`
      );
      setAllPage(0);
      loadAllAttendance();
    } catch (err) {
      setError(getApiErrorMessage(err, "Failed to mark absent"));
    } finally {
      setMarkLoading(false);
    }
  };

  const closeOverride = () => {
    setShowOverride(false);
    setOverrideTarget(null);
    setOverrideForm(emptyOverrideForm);
    setOverrideEmpId("");
  };

  const handleOverrideSave = async () => {
    setOverrideSaving(true);
    setError("");
    setSuccess("");

    const payload = {
      attendanceDate: overrideForm.attendanceDate || null,
      checkInTime:    overrideForm.checkInTime    || null,
      checkOutTime:   overrideForm.checkOutTime   || null,
      status:         overrideForm.status         || null,
      notes:          overrideForm.notes          || null,
    };

    try {
      if (overrideTarget) {
        await API.put(`/attendance/${overrideTarget.id}`, payload);
        setSuccess("Attendance record updated successfully");
      } else {
        if (!overrideEmpId) {
          setError("Employee ID is required");
          return;
        }
        await API.post(`/attendance/employee/${overrideEmpId}/override`, payload);
        setSuccess("Attendance record created successfully");
      }
      closeOverride();
      loadAllAttendance();
    } catch (err) {
      setError(getApiErrorMessage(err, "Failed to save attendance record"));
    } finally {
      setOverrideSaving(false);
    }
  };

  // ── Today status badge ────────────────────────────────────────────────────

  const renderTodayCard = () => {
    const isLoading = todayRecord === undefined;

    return (
      <CCard className="mb-4">
        <CCardHeader><strong>Today — {formatDate(today())}</strong></CCardHeader>
        <CCardBody>
          {isLoading ? (
            <CSpinner size="sm" />
          ) : (
            <CRow className="align-items-center">
              <CCol md={6}>
                {todayRecord ? (
                  <div>
                    <StatusBadge status={todayRecord.status} className="me-2" />
                    <span className="me-3">In: <strong>{fmt(todayRecord.checkInTime)}</strong></span>
                    {todayRecord.checkOutTime && (
                      <span className="me-3">Out: <strong>{fmt(todayRecord.checkOutTime)}</strong></span>
                    )}
                    {todayRecord.hoursWorked != null && (
                      <span>Hours: <strong>{todayRecord.hoursWorked}h</strong></span>
                    )}
                  </div>
                ) : (
                  <span className="text-muted">No attendance record for today yet.</span>
                )}
              </CCol>
              <CCol md={6} className="text-md-end mt-2 mt-md-0">
                {!todayRecord && (
                  <CButton
                    color="success"
                    disabled={actionLoading}
                    onClick={handleCheckIn}
                  >
                    {actionLoading ? <CSpinner size="sm" /> : "Check In"}
                  </CButton>
                )}
                {todayRecord && !todayRecord.checkOutTime && (
                  <CButton
                    color="warning"
                    disabled={actionLoading}
                    onClick={handleCheckOut}
                  >
                    {actionLoading ? <CSpinner size="sm" /> : "Check Out"}
                  </CButton>
                )}
                {todayRecord && todayRecord.checkOutTime && (
                  <span className="text-success fw-semibold">✓ Done for today</span>
                )}
              </CCol>
            </CRow>
          )}
        </CCardBody>
      </CCard>
    );
  };

  // ── Summary card ──────────────────────────────────────────────────────────

  const renderSummary = () => (
    <CCard className="mb-4">
      <CCardHeader>
        <strong>Monthly Summary</strong>
      </CCardHeader>
      <CCardBody>
        <CRow className="mb-3 g-2">
          <CCol xs={6} md={3}>
            <CFormLabel>Year</CFormLabel>
            <CFormInput
              type="number"
              min={2000}
              max={thisYear()}
              value={summaryYear}
              onChange={(e) => setSummaryYear(Number(e.target.value))}
            />
          </CCol>
          <CCol xs={6} md={3}>
            <CFormLabel>Month</CFormLabel>
            <CFormSelect
              value={summaryMonth}
              onChange={(e) => setSummaryMonth(Number(e.target.value))}
            >
              {Array.from({ length: 12 }, (_, i) => (
                <option key={i + 1} value={i + 1}>
                  {new Date(0, i).toLocaleString("default", { month: "long" })}
                </option>
              ))}
            </CFormSelect>
          </CCol>
        </CRow>

        {summaryLoading ? (
          <CSpinner color="primary" />
        ) : summary ? (
          <CRow className="text-center g-3">
            {[
              { label: "Present",    value: summary.presentDays,      color: "success" },
              { label: "Absent",     value: summary.absentDays,       color: "danger"  },
              { label: "Half Day",   value: summary.halfDays,         color: "warning" },
              { label: "On Leave",   value: summary.onLeaveDays,      color: "info"    },
              { label: "Holidays",   value: summary.holidayDays,      color: "secondary"},
              { label: "Hrs Worked", value: `${summary.totalHoursWorked}h`, color: "primary" },
            ].map(({ label, value, color }) => (
              <CCol key={label} xs={6} md={2}>
                <div className={`border rounded p-2 border-${color}`}>
                  <div className={`fs-4 fw-bold text-${color}`}>{value}</div>
                  <div className="small text-muted">{label}</div>
                </div>
              </CCol>
            ))}
          </CRow>
        ) : null}
      </CCardBody>
    </CCard>
  );

  // ── My records table ──────────────────────────────────────────────────────

  const renderMyTable = () => (
    <CCard className="mb-4">
      <CCardHeader><strong>My Attendance Records</strong></CCardHeader>
      <CCardBody>
        {/* Filters */}
        <CRow className="mb-3 g-2 align-items-end">
          <CCol xs={12} md={3}>
            <CFormLabel>From</CFormLabel>
            <CFormInput
              type="date"
              value={myFromDate}
              onChange={(e) => setMyFromDate(e.target.value)}
            />
          </CCol>
          <CCol xs={12} md={3}>
            <CFormLabel>To</CFormLabel>
            <CFormInput
              type="date"
              value={myToDate}
              onChange={(e) => setMyToDate(e.target.value)}
            />
          </CCol>
          <CCol xs={12} md={3}>
            <CFormLabel>Status</CFormLabel>
            <CFormSelect
              value={myStatus}
              onChange={(e) => setMyStatus(e.target.value as AttendanceStatus | "")}
            >
              <option value="">All</option>
              <option value="PRESENT">Present</option>
              <option value="ABSENT">Absent</option>
              <option value="HALF_DAY">Half Day</option>
              <option value="ON_LEAVE">On Leave</option>
              <option value="HOLIDAY">Holiday</option>
            </CFormSelect>
          </CCol>
          <CCol xs={12} md={3}>
            <CButton
              color="primary"
              className="w-100"
              onClick={() => { setMyPage(0); loadMyAttendance(); }}
            >
              Filter
            </CButton>
          </CCol>
        </CRow>

        {myLoading ? (
          <CSpinner color="primary" />
        ) : (
          <>
            <CardTable>
              <CTable hover bordered responsive>
                <CTableHead>
                  <CTableRow>
                    <CTableHeaderCell>Date</CTableHeaderCell>
                    <CTableHeaderCell>Check In</CTableHeaderCell>
                    <CTableHeaderCell>Check Out</CTableHeaderCell>
                    <CTableHeaderCell>Hours</CTableHeaderCell>
                    <CTableHeaderCell>Status</CTableHeaderCell>
                    <CTableHeaderCell>Notes</CTableHeaderCell>
                  </CTableRow>
                </CTableHead>
                <CTableBody>
                  {myRecords.length === 0 ? (
                    <CTableRow>
                      <CTableDataCell colSpan={6} className="text-center text-muted">
                        No records found
                      </CTableDataCell>
                    </CTableRow>
                  ) : (
                    myRecords.map((r) => (
                      <CTableRow key={r.id}>
                        <CTableDataCell>{formatDate(r.attendanceDate)}</CTableDataCell>
                        <CTableDataCell>{fmt(r.checkInTime)}</CTableDataCell>
                        <CTableDataCell>{fmt(r.checkOutTime)}</CTableDataCell>
                        <CTableDataCell>{r.hoursWorked != null ? `${r.hoursWorked}h` : "—"}</CTableDataCell>
                        <CTableDataCell>
                          <StatusBadge status={r.status} />
                        </CTableDataCell>
                        <CTableDataCell>{r.notes || "—"}</CTableDataCell>
                      </CTableRow>
                    ))
                  )}
                </CTableBody>
              </CTable>
            </CardTable>

            <div className="d-flex justify-content-between mt-2">
              <CButton color="secondary" disabled={myPage === 0} onClick={() => setMyPage((p) => p - 1)}>
                Prev
              </CButton>
              <span className="align-self-center">Page {myPage + 1}</span>
              <CButton
                color="secondary"
                disabled={(myPage + 1) * pageSize >= myTotal}
                onClick={() => setMyPage((p) => p + 1)}
              >
                Next
              </CButton>
            </div>
          </>
        )}
      </CCardBody>
    </CCard>
  );

  // ── HR: All records table ─────────────────────────────────────────────────

  const renderAllTable = () => (
    <CCard className="mb-4">
      <CCardHeader className="d-flex justify-content-between align-items-center">
        <strong>All Employee Attendance</strong>
        <div className="d-flex align-items-center gap-2 flex-wrap justify-content-end">
          <CFormInput
            type="date"
            size="sm"
            style={{ width: "10.5rem" }}
            aria-label="Day to mark absent"
            title="A finished day. Everyone with no record on it is marked absent (or on leave)."
            max={yesterday()}
            value={markDate}
            onChange={(e) => setMarkDate(e.target.value)}
          />
          <CButton
            color="warning"
            size="sm"
            disabled={markLoading || !markDate}
            onClick={handleMarkAbsent}
          >
            {markLoading ? "Marking..." : "Mark absent"}
          </CButton>
          <CButton color="primary" size="sm" onClick={openOverrideNew}>
            + Override / Add Record
          </CButton>
        </div>
      </CCardHeader>
      <CCardBody>
        <CRow className="mb-3 g-2 align-items-end">
          <CCol xs={12} md={4}>
            <CFormLabel>From</CFormLabel>
            <CFormInput
              type="date"
              value={allFromDate}
              onChange={(e) => setAllFromDate(e.target.value)}
            />
          </CCol>
          <CCol xs={12} md={4}>
            <CFormLabel>To</CFormLabel>
            <CFormInput
              type="date"
              value={allToDate}
              onChange={(e) => setAllToDate(e.target.value)}
            />
          </CCol>
          <CCol xs={12} md={4}>
            <CButton
              color="primary"
              className="w-100"
              onClick={() => { setAllPage(0); loadAllAttendance(); }}
            >
              Filter
            </CButton>
          </CCol>
        </CRow>

        {allLoading ? (
          <CSpinner color="primary" />
        ) : (
          <>
            <CardTable>
              <CTable hover bordered responsive>
                <CTableHead>
                  <CTableRow>
                    <CTableHeaderCell>Employee</CTableHeaderCell>
                    <CTableHeaderCell>Date</CTableHeaderCell>
                    <CTableHeaderCell>Check In</CTableHeaderCell>
                    <CTableHeaderCell>Check Out</CTableHeaderCell>
                    <CTableHeaderCell>Hours</CTableHeaderCell>
                    <CTableHeaderCell>Status</CTableHeaderCell>
                    <CTableHeaderCell>Notes</CTableHeaderCell>
                    <CTableHeaderCell>Actions</CTableHeaderCell>
                  </CTableRow>
                </CTableHead>
                <CTableBody>
                  {allRecords.length === 0 ? (
                    <CTableRow>
                      <CTableDataCell colSpan={8} className="text-center text-muted">
                        No records found
                      </CTableDataCell>
                    </CTableRow>
                  ) : (
                    allRecords.map((r) => (
                      <CTableRow key={r.id}>
                        <CTableDataCell><PersonName name={r.employeeName} /></CTableDataCell>
                        <CTableDataCell>{formatDate(r.attendanceDate)}</CTableDataCell>
                        <CTableDataCell>{fmt(r.checkInTime)}</CTableDataCell>
                        <CTableDataCell>{fmt(r.checkOutTime)}</CTableDataCell>
                        <CTableDataCell>{r.hoursWorked != null ? `${r.hoursWorked}h` : "—"}</CTableDataCell>
                        <CTableDataCell>
                          <StatusBadge status={r.status} />
                        </CTableDataCell>
                        <CTableDataCell>{r.notes || "—"}</CTableDataCell>
                        <CTableDataCell>
                          <CButton
                            size="sm"
                            color="primary"
                            onClick={() => openOverrideEdit(r)}
                          >
                            Edit
                          </CButton>
                        </CTableDataCell>
                      </CTableRow>
                    ))
                  )}
                </CTableBody>
              </CTable>
            </CardTable>

            <div className="d-flex justify-content-between mt-2">
              <CButton color="secondary" disabled={allPage === 0} onClick={() => setAllPage((p) => p - 1)}>
                Prev
              </CButton>
              <span className="align-self-center">Page {allPage + 1}</span>
              <CButton
                color="secondary"
                disabled={(allPage + 1) * pageSize >= allTotal}
                onClick={() => setAllPage((p) => p + 1)}
              >
                Next
              </CButton>
            </div>
          </>
        )}
      </CCardBody>
    </CCard>
  );

  // ── Override modal ────────────────────────────────────────────────────────

  const renderOverrideModal = () => (
    <CModal visible={showOverride} onClose={closeOverride}>
      <CModalHeader>
        <CModalTitle>
          {overrideTarget ? "Edit Attendance Record" : "Add / Override Attendance"}
        </CModalTitle>
      </CModalHeader>
      <CModalBody>
        {!overrideTarget && (
          <div className="mb-3">
            <CFormLabel>Employee ID</CFormLabel>
            <CFormInput
              type="number"
              placeholder="Enter employee ID"
              value={overrideEmpId}
              onChange={(e) => setOverrideEmpId(e.target.value)}
            />
          </div>
        )}

        <div className="mb-3">
          <CFormLabel>Date</CFormLabel>
          <CFormInput
            type="date"
            value={overrideForm.attendanceDate}
            disabled={!!overrideTarget}
            onChange={(e) =>
              setOverrideForm((f) => ({ ...f, attendanceDate: e.target.value }))
            }
          />
        </div>

        <CRow className="mb-3">
          <CCol>
            <CFormLabel>Check In Time</CFormLabel>
            <CFormInput
              type="time"
              value={overrideForm.checkInTime}
              onChange={(e) =>
                setOverrideForm((f) => ({ ...f, checkInTime: e.target.value }))
              }
            />
          </CCol>
          <CCol>
            <CFormLabel>Check Out Time</CFormLabel>
            <CFormInput
              type="time"
              value={overrideForm.checkOutTime}
              onChange={(e) =>
                setOverrideForm((f) => ({ ...f, checkOutTime: e.target.value }))
              }
            />
          </CCol>
        </CRow>

        <div className="mb-3">
          <CFormLabel>Status</CFormLabel>
          <CFormSelect
            value={overrideForm.status}
            onChange={(e) =>
              setOverrideForm((f) => ({ ...f, status: e.target.value as AttendanceStatus | "" }))
            }
          >
            <option value="">— Select —</option>
            <option value="PRESENT">Present</option>
            <option value="ABSENT">Absent</option>
            <option value="HALF_DAY">Half Day</option>
            <option value="ON_LEAVE">On Leave</option>
            <option value="HOLIDAY">Holiday</option>
          </CFormSelect>
        </div>

        <div className="mb-1">
          <CFormLabel>Notes</CFormLabel>
          <CFormInput
            placeholder="Optional notes"
            value={overrideForm.notes}
            onChange={(e) =>
              setOverrideForm((f) => ({ ...f, notes: e.target.value }))
            }
          />
        </div>
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" variant="outline" onClick={closeOverride}>
          Cancel
        </CButton>
        <CButton color="primary" disabled={overrideSaving} onClick={handleOverrideSave}>
          {overrideSaving ? "Saving..." : "Save"}
        </CButton>
      </CModalFooter>
    </CModal>
  );

  // ── Render ────────────────────────────────────────────────────────────────

  return (
    <>
      {success && <CAlert color="success" dismissible onClose={() => setSuccess("")}>{success}</CAlert>}
      {error   && <CAlert color="danger"  dismissible onClose={() => setError("")}>{error}</CAlert>}

      {isHR ? (
        <CTabs activeItemKey="my">
          <CTabList variant="tabs" className="mb-3">
            <CTab itemKey="my">My Attendance</CTab>
            <CTab itemKey="all">Manage Attendance</CTab>
          </CTabList>

          <CTabContent>
            <CTabPanel itemKey="my">
              {renderTodayCard()}
              {renderSummary()}
              {renderMyTable()}
            </CTabPanel>

            <CTabPanel itemKey="all">
              {renderAllTable()}
            </CTabPanel>
          </CTabContent>
        </CTabs>
      ) : (
        <>
          {renderTodayCard()}
          {renderSummary()}
          {renderMyTable()}
        </>
      )}

      {renderOverrideModal()}
    </>
  );
}
