import { useEffect, useState } from "react";
import {
  CAlert, CButton, CCol, CFormInput, CFormSelect, CModal, CModalBody, CModalHeader, CModalTitle, CRow, CSpinner,
} from "@coreui/react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";

interface Warning {
  code: string;
  message: string;
}

interface Review {
  draftsChecked: number;
  aiAvailable: boolean;
  flagged: { payrollId: number; employeeName: string; warnings: Warning[] }[];
}

const fetchReview = (month: number, year: number) =>
  API.get<Review>("/payroll/review", { params: { month, year } }).then((res) => res.data);

const MONTHS = ["January", "February", "March", "April", "May", "June",
  "July", "August", "September", "October", "November", "December"];

/** A button that lists the drafts of a month worth checking before they are approved. */
export function DraftReviewButton() {
  const today = new Date();
  const [visible, setVisible] = useState(false);
  const [month, setMonth] = useState(today.getMonth() + 1);
  const [year, setYear] = useState(today.getFullYear());
  const [review, setReview] = useState<Review | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [summary, setSummary] = useState("");
  const [summaryError, setSummaryError] = useState("");
  const [summarising, setSummarising] = useState(false);

  const reset = () => {
    setReview(null);
    setSummary("");
    setSummaryError("");
  };

  const summarise = async () => {
    setSummarising(true);
    setSummaryError("");
    try {
      const res = await API.get<{ summary: string }>("/payroll/review/summary", { params: { month, year } });
      setSummary(res.data.summary);
    } catch (err) {
      setSummaryError(getApiErrorMessage(err, "Could not summarise"));
    } finally {
      setSummarising(false);
    }
  };

  const check = async () => {
    setLoading(true);
    setError("");
    reset();
    try {
      setReview(await fetchReview(month, year));
    } catch (err) {
      setError(getApiErrorMessage(err, "Could not check the drafts"));
    } finally {
      setLoading(false);
    }
  };

  const open = () => {
    reset();
    setError("");
    setVisible(true);
  };

  return (
    <>
      <CButton color="warning" variant="outline" onClick={open}>Check drafts</CButton>
      <CModal visible={visible} onClose={() => setVisible(false)} scrollable>
        <CModalHeader>
          <CModalTitle>Check draft payslips</CModalTitle>
        </CModalHeader>
        <CModalBody>
          <CRow className="g-2 mb-3">
            <CCol>
              <CFormSelect aria-label="Month" disabled={loading || summarising} value={month} onChange={(e) => { setMonth(Number(e.target.value)); reset(); }}>
                {MONTHS.map((name, i) => <option key={name} value={i + 1}>{name}</option>)}
              </CFormSelect>
            </CCol>
            <CCol>
              <CFormInput aria-label="Year" disabled={loading || summarising} type="number" value={year} onChange={(e) => { setYear(Number(e.target.value)); reset(); }} />
            </CCol>
            <CCol xs="auto">
              <CButton color="primary" onClick={check} disabled={loading || summarising}>
                {loading ? <CSpinner size="sm" /> : "Check"}
              </CButton>
            </CCol>
          </CRow>

          {error && <CAlert color="danger">{error}</CAlert>}

          {review && review.draftsChecked === 0 && <CAlert color="info">There are no drafts for this month.</CAlert>}
          {review && review.draftsChecked > 0 && (
            <>
              <p className="text-body-secondary">
                Checked {review.draftsChecked} draft{review.draftsChecked === 1 ? "" : "s"}:{" "}
                {review.flagged.length === 0 ? "nothing unusual found." : `${review.flagged.length} to look at.`}
              </p>
              {review.aiAvailable && review.flagged.length > 0 && !summary && (
                <CButton color="primary" variant="outline" size="sm" className="mb-3" onClick={summarise} disabled={summarising}>
                  {summarising ? <CSpinner size="sm" /> : "Summarise with AI"}
                </CButton>
              )}
              {summaryError && <CAlert color="danger">{summaryError}</CAlert>}
              {summary && (
                <CAlert color="info">
                  {summary}
                  <div className="small mt-2">Written by AI. No names or amounts were sent. The list below is what counts.</div>
                </CAlert>
              )}
              {review.flagged.map((item) => (
                <CAlert key={item.payrollId} color="warning">
                  <strong>{item.employeeName}</strong> <span className="small">(#{item.payrollId})</span>
                  <ul className="mb-0">
                    {item.warnings.map((w) => <li key={w.code}>{w.message}</li>)}
                  </ul>
                </CAlert>
              ))}
            </>
          )}
        </CModalBody>
      </CModal>
    </>
  );
}

/** The warnings of one draft, shown where it is about to be approved. Approval is never blocked. */
export function PayslipWarnings({ payrollId, month, year }: { payrollId: number; month: number; year: number }) {
  const [warnings, setWarnings] = useState<Warning[]>([]);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let current = true;
    fetchReview(month, year)
      .then((review) => {
        if (current) setWarnings(review.flagged.find((item) => item.payrollId === payrollId)?.warnings ?? []);
      })
      .catch(() => { if (current) setFailed(true); });
    return () => { current = false; };
  }, [payrollId, month, year]);

  if (failed) {
    return <p className="small text-body-secondary">The automatic check could not run.</p>;
  }
  if (warnings.length === 0) {
    return null;
  }
  return (
    <CAlert color="warning">
      <strong>Check before approving</strong>
      <ul className="mb-0">
        {warnings.map((w) => <li key={w.code}>{w.message}</li>)}
      </ul>
    </CAlert>
  );
}
