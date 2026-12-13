import { useState } from "react";
import { CButton, CSpinner } from "@coreui/react";
import API from "../../api/axios";

interface Props {
  payslipId: number;
  month: number;
  year: number;
}

/**
 * Downloads a payslip PDF. A plain link would not carry the access token, so the file is
 * fetched through the API client and handed to the browser.
 */
export default function PayslipDownloadButton({ payslipId, month, year }: Props) {
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);

  const download = async () => {
    setBusy(true);
    setFailed(false);
    try {
      const res = await API.get<Blob>(`/payroll/${payslipId}/pdf`, { responseType: "blob" });
      const url = URL.createObjectURL(res.data);
      const link = document.createElement("a");
      link.href = url;
      link.download = `payslip-${year}-${String(month).padStart(2, "0")}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      {failed && (
        <span className="text-danger small me-2" role="alert">
          Could not download the PDF
        </span>
      )}
      <CButton color="primary" onClick={download} disabled={busy}>
        {busy ? <CSpinner size="sm" /> : "Download PDF"}
      </CButton>
    </>
  );
}
