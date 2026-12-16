import { useEffect, useState } from "react";
import { CButton, CFormLabel, CFormTextarea, CSpinner } from "@coreui/react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";

export interface LeaveDraft {
  leaveType: "ANNUAL" | "SICK" | "CASUAL" | "MATERNITY" | "UNPAID" | null;
  startDate: string;
  endDate: string;
  reason: string;
}

/**
 * Lets an employee describe a leave in a sentence and hands back form values. It submits nothing,
 * and stays hidden while the server has no AI to read the sentence with.
 */
export default function LeaveDraftBox({ onDraft }: { onDraft: (draft: LeaveDraft) => void }) {
  const [available, setAvailable] = useState(false);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    API.get<{ available: boolean }>("/leaves/draft")
      .then((res) => {
        if (!cancelled) setAvailable(res.data.available === true);
      })
      .catch(() => {
        // The ordinary form below works without this box.
      });
    return () => { cancelled = true; };
  }, []);

  const fill = async () => {
    setBusy(true);
    setError("");
    try {
      const res = await API.post<LeaveDraft>("/leaves/draft", { text: text.trim() });
      onDraft(res.data);
    } catch (err) {
      setError(getApiErrorMessage(err, "Could not read that. Please fill in the form."));
    } finally {
      setBusy(false);
    }
  };

  if (!available) return null;

  return (
    <div className="mb-3 p-2 border rounded">
      <CFormLabel htmlFor="leave-sentence">Describe your leave (optional)</CFormLabel>
      <CFormTextarea
        id="leave-sentence"
        rows={2}
        maxLength={300}
        placeholder="I need next Sunday and Monday off for a family event"
        value={text}
        onChange={(e) => setText(e.target.value)}
      />
      <small className="d-block text-muted mb-2">
        This text is sent to Google Gemini. Leave out health or other private details.
      </small>
      <CButton color="info" variant="outline" size="sm" onClick={fill} disabled={busy || !text.trim()}>
        {busy ? <CSpinner size="sm" /> : "Fill the form"}
      </CButton>
      {error && (
        <span className="text-danger small ms-2" role="alert">
          {error}
        </span>
      )}
    </div>
  );
}
