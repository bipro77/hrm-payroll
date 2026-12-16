import { useState } from "react";
import { CAlert, CButton, CSpinner } from "@coreui/react";
import API from "../../api/axios";

interface Explanation {
  explanation: string;
  source: "AI" | "SUMMARY";
}

/** A button that explains a released payslip in plain language. */
export default function PayslipExplanation({ payslipId }: { payslipId: number }) {
  const [result, setResult] = useState<Explanation | null>(null);
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);

  const explain = async () => {
    setBusy(true);
    setFailed(false);
    try {
      const res = await API.get<Explanation>(`/payroll/${payslipId}/explanation`);
      setResult(res.data);
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  };

  if (result) {
    return (
      <CAlert color="info" className="mt-3 mb-0">
        <div style={{ whiteSpace: "pre-line" }}>{result.explanation}</div>
        <small className="d-block mt-2 opacity-75">
          {result.source === "AI"
            ? "Written by AI. If it differs from the payslip above, the payslip is correct."
            : "Standard summary of this payslip."}
        </small>
      </CAlert>
    );
  }

  return (
    <div className="mt-3">
      <CButton color="info" variant="outline" onClick={explain} disabled={busy}>
        {busy ? <CSpinner size="sm" /> : "Explain this payslip"}
      </CButton>
      {failed && (
        <span className="text-danger small ms-2" role="alert">
          Could not explain this payslip
        </span>
      )}
    </div>
  );
}
