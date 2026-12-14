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
  CFormInput,
  CFormLabel,
  CFormSelect,
  CRow,
  CSpinner,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from "@coreui/react";
import CardTable from "../../components/CardTable";

// ─────────────────────────────────────────────
// Types (mirror AuditAction / AuditLogResponse on the backend)
// ─────────────────────────────────────────────

const AUDIT_ACTIONS = [
  "LOGIN_FAILED",
  "LOGIN_BLOCKED_RATE_LIMIT",
  "REFRESH_TOKEN_REUSE_DETECTED",
  "PASSWORD_CHANGED",
  "USER_REGISTERED",
  "USER_ROLE_CHANGED",
  "USER_STATUS_CHANGED",
  "EMPLOYEE_DELETED",
  "PAYROLL_GENERATED",
  "PAYROLL_BULK_GENERATED",
  "PAYROLL_STATUS_CHANGED",
  "PAYROLL_DELETED",
  "PAYROLL_VIEWED",
  "PAYROLL_LIST_VIEWED",
  "EMPLOYEE_VIEWED",
  "EMPLOYEE_LIST_VIEWED",
  "AUDIT_LOG_VIEWED",
] as const;

type AuditAction = (typeof AUDIT_ACTIONS)[number];

interface AuditLogEntry {
  id: number;
  occurredAt: string;
  actor: string;
  action: AuditAction;
  targetType: string | null;
  targetId: string | null;
  details: string | null;
}

interface PagedAuditLogs {
  content: AuditLogEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** Filters exactly as typed in the form. Dates are datetime-local strings. */
interface Filters {
  action: AuditAction | "";
  actor: string;
  from: string;
  to: string;
}

// ─────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────

const PAGE_SIZE = 20;

const EMPTY_FILTERS: Filters = { action: "", actor: "", from: "", to: "" };

/** Security-relevant failures stand out; reads and routine changes use calmer colours. */
function actionColor(action: AuditAction): string {
  switch (action) {
    case "LOGIN_FAILED":
    case "LOGIN_BLOCKED_RATE_LIMIT":
    case "REFRESH_TOKEN_REUSE_DETECTED":
      return "danger";
    case "EMPLOYEE_DELETED":
    case "PAYROLL_DELETED":
    case "USER_ROLE_CHANGED":
    case "USER_STATUS_CHANGED":
      return "warning";
    case "PAYROLL_VIEWED":
    case "PAYROLL_LIST_VIEWED":
    case "EMPLOYEE_VIEWED":
    case "EMPLOYEE_LIST_VIEWED":
    case "AUDIT_LOG_VIEWED":
      return "info";
    default:
      return "secondary";
  }
}

function actionLabel(action: AuditAction): string {
  return action
    .toLowerCase()
    .split("_")
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");
}

function formatTime(iso: string): string {
  return new Date(iso).toLocaleString("en-GB", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

/** datetime-local gives local time without a zone, so convert it to an exact instant. */
function toInstant(localDateTime: string): string | undefined {
  if (!localDateTime) return undefined;
  const date = new Date(localDateTime);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

function toParams(filters: Filters, page: number) {
  return {
    page,
    size: PAGE_SIZE,
    action: filters.action || undefined,
    actor: filters.actor.trim() || undefined,
    from: toInstant(filters.from),
    to: toInstant(filters.to),
  };
}

// ─────────────────────────────────────────────
// Component
// ─────────────────────────────────────────────

export default function AuditLogPage() {
  // What the user is typing, versus what was actually applied to the query.
  const [draft, setDraft] = useState<Filters>(EMPTY_FILTERS);
  const [applied, setApplied] = useState<Filters>(EMPTY_FILTERS);
  const [page, setPage] = useState(0);
  const [reloadKey, setReloadKey] = useState(0);

  const [entries, setEntries] = useState<AuditLogEntry[]>([]);
  const [total, setTotal] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [filterError, setFilterError] = useState("");

  // The spinner is switched on by the user actions below (apply, reset, page, refresh), not
  // inside the effect, which only reacts to the response.
  useEffect(() => {
    // Ignore a response that arrives after the filters or page changed again.
    let cancelled = false;

    API.get<PagedAuditLogs>("/admin/audit-logs", { params: toParams(applied, page) })
      .then((res) => {
        if (cancelled) return;
        setError("");
        setEntries(res.data.content);
        setTotal(res.data.totalElements);
        setTotalPages(res.data.totalPages);
      })
      .catch((err) => {
        if (cancelled) return;
        setEntries([]);
        setTotal(0);
        setTotalPages(0);
        setError(getApiErrorMessage(err, "Failed to load the audit log"));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [applied, page, reloadKey]);

  /** Starts a new query. Bumping reloadKey guarantees a fetch even if nothing else changed. */
  const runQuery = (nextFilters: Filters, nextPage: number) => {
    setLoading(true);
    setPage(nextPage);
    setApplied(nextFilters);
    setReloadKey((key) => key + 1);
  };

  const applyFilters = () => {
    if (draft.from && draft.to && new Date(draft.from) > new Date(draft.to)) {
      setFilterError("The start time must not be after the end time");
      return;
    }
    setFilterError("");
    runQuery(draft, 0);
  };

  const resetFilters = () => {
    setFilterError("");
    setDraft(EMPTY_FILTERS);
    runQuery(EMPTY_FILTERS, 0);
  };

  return (
    <CCard>
      <CCardHeader className="d-flex align-items-center justify-content-between">
        <strong>Audit Log</strong>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          disabled={loading}
          onClick={() => runQuery(applied, page)}
        >
          Refresh
        </CButton>
      </CCardHeader>

      <CCardBody>
        <p className="text-muted small mb-3">
          A permanent record of sensitive actions. Entries cannot be edited or deleted. Opening this
          page is recorded too.
        </p>

        {/* ── Filters ─────────────────────────────────────────── */}
        <CRow className="g-3 mb-3">
          <CCol md={3}>
            <CFormLabel htmlFor="audit-action">Action</CFormLabel>
            <CFormSelect
              id="audit-action"
              value={draft.action}
              onChange={(e) =>
                setDraft((f) => ({ ...f, action: e.target.value as AuditAction | "" }))
              }
            >
              <option value="">All actions</option>
              {AUDIT_ACTIONS.map((action) => (
                <option key={action} value={action}>
                  {actionLabel(action)}
                </option>
              ))}
            </CFormSelect>
          </CCol>

          <CCol md={3}>
            <CFormLabel htmlFor="audit-actor">User</CFormLabel>
            <CFormInput
              id="audit-actor"
              placeholder="Username"
              maxLength={100}
              value={draft.actor}
              onChange={(e) => setDraft((f) => ({ ...f, actor: e.target.value }))}
              onKeyDown={(e) => {
                if (e.key === "Enter") applyFilters();
              }}
            />
          </CCol>

          <CCol md={3}>
            <CFormLabel htmlFor="audit-from">From</CFormLabel>
            <CFormInput
              id="audit-from"
              type="datetime-local"
              value={draft.from}
              onChange={(e) => setDraft((f) => ({ ...f, from: e.target.value }))}
            />
          </CCol>

          <CCol md={3}>
            <CFormLabel htmlFor="audit-to">To</CFormLabel>
            <CFormInput
              id="audit-to"
              type="datetime-local"
              value={draft.to}
              min={draft.from || undefined}
              onChange={(e) => setDraft((f) => ({ ...f, to: e.target.value }))}
            />
          </CCol>
        </CRow>

        <div className="d-flex gap-2 mb-3">
          <CButton color="primary" onClick={applyFilters} disabled={loading}>
            Apply filters
          </CButton>
          <CButton color="secondary" variant="outline" onClick={resetFilters} disabled={loading}>
            Reset
          </CButton>
        </div>

        {filterError && (
          <CAlert color="warning" dismissible onClose={() => setFilterError("")}>
            {filterError}
          </CAlert>
        )}
        {error && (
          <CAlert color="danger" dismissible onClose={() => setError("")}>
            {error}
          </CAlert>
        )}

        {/* ── Results ─────────────────────────────────────────── */}
        {loading ? (
          <div className="text-center py-4">
            <CSpinner color="primary" />
          </div>
        ) : (
          <>
            <CardTable>
              <CTable hover bordered responsive>
                <CTableHead>
                  <CTableRow>
                    <CTableHeaderCell>When</CTableHeaderCell>
                    <CTableHeaderCell>User</CTableHeaderCell>
                    <CTableHeaderCell>Action</CTableHeaderCell>
                    <CTableHeaderCell>Record</CTableHeaderCell>
                    <CTableHeaderCell>Details</CTableHeaderCell>
                  </CTableRow>
                </CTableHead>

                <CTableBody>
                  {entries.length === 0 ? (
                    <CTableRow>
                      <CTableDataCell colSpan={5} className="text-center text-muted py-4">
                        No audit entries found
                      </CTableDataCell>
                    </CTableRow>
                  ) : (
                    entries.map((entry) => (
                      <CTableRow key={entry.id}>
                        <CTableDataCell className="text-nowrap">
                          {formatTime(entry.occurredAt)}
                        </CTableDataCell>
                        <CTableDataCell>{entry.actor}</CTableDataCell>
                        <CTableDataCell>
                          <CBadge color={actionColor(entry.action)}>{actionLabel(entry.action)}</CBadge>
                        </CTableDataCell>
                        <CTableDataCell className="text-nowrap">
                          {entry.targetType
                            ? `${entry.targetType}${entry.targetId ? ` #${entry.targetId}` : ""}`
                            : "—"}
                        </CTableDataCell>
                        <CTableDataCell className="small text-muted">
                          {entry.details || "—"}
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
                onClick={() => runQuery(applied, page - 1)}
              >
                Prev
              </CButton>
              <span className="text-muted small">
                Page {page + 1} of {Math.max(totalPages, 1)} &nbsp;·&nbsp; {total} entr
                {total === 1 ? "y" : "ies"}
              </span>
              <CButton
                color="secondary"
                disabled={page + 1 >= totalPages}
                onClick={() => runQuery(applied, page + 1)}
              >
                Next
              </CButton>
            </div>
          </>
        )}
      </CCardBody>
    </CCard>
  );
}
