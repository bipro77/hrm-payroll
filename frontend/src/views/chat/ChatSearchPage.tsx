import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { CButton, CCard, CCardBody, CFormInput, CSpinner } from "@coreui/react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";

interface Answer {
  answer: string;
  items: string[];
  link: string | null;
}

interface Exchange {
  id: number;
  question: string;
  reply?: Answer;
  error?: string;
}

/**
 * Asks questions about the signed-in user's HR data in everyday words. The exchanges live only in
 * this page: they are gone when the user leaves it.
 */
export default function ChatSearchPage() {
  const [available, setAvailable] = useState<boolean | null>(null);
  const [examples, setExamples] = useState<string[]>([]);
  const [exchanges, setExchanges] = useState<Exchange[]>([]);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const nextId = useRef(0);

  useEffect(() => {
    let cancelled = false;
    API.get<{ available: boolean; examples: string[] }>("/chat")
      .then((res) => {
        if (cancelled) return;
        setAvailable(res.data.available === true);
        setExamples(res.data.examples ?? []);
      })
      .catch(() => {
        if (!cancelled) setAvailable(false);
      });
    return () => { cancelled = true; };
  }, []);

  const ask = async (question: string) => {
    if (!question || busy) return;
    const id = nextId.current++;
    setBusy(true);
    setText("");
    setExchanges((list) => [...list, { id, question }]);
    const settle = (result: Partial<Exchange>) =>
      setExchanges((list) => list.map((e) => (e.id === id ? { ...e, ...result } : e)));
    try {
      const res = await API.post<Answer>("/chat", { question });
      settle({ reply: res.data });
    } catch (err) {
      settle({ error: getApiErrorMessage(err, "Could not answer that. Please try again.") });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <h4 className="mb-1">Ask PayCore</h4>
      <p className="text-muted">Find leave, payslip and employee information by asking for it.</p>

      {available === null && <CSpinner />}
      {available === false && <p>AI is switched off, so chat search is not available.</p>}

      {available && (
        <CCard>
          <CCardBody>
            <div className="d-flex flex-wrap gap-2 mb-3">
              {examples.map((example) => (
                <CButton key={example} color="secondary" variant="outline" size="sm"
                  disabled={busy} onClick={() => ask(example)}>
                  {example}
                </CButton>
              ))}
            </div>

            <div aria-live="polite">
              {exchanges.map((exchange) => (
                <div key={exchange.id} className="mb-3">
                  <div className="fw-semibold">{exchange.question}</div>
                  <div className="p-2 border rounded mt-1">
                    {!exchange.reply && !exchange.error && <CSpinner size="sm" />}
                    {exchange.error && <div className="text-danger" role="alert">{exchange.error}</div>}
                    {exchange.reply && (
                      <>
                        <div>{exchange.reply.answer}</div>
                        {exchange.reply.items.length > 0 && (
                          <ul className="mb-1 mt-1">
                            {exchange.reply.items.map((item, i) => <li key={i}>{item}</li>)}
                          </ul>
                        )}
                        {exchange.reply.link && <Link to={exchange.reply.link}>Open page</Link>}
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>

            <form className="d-flex gap-2" onSubmit={(e) => { e.preventDefault(); ask(text.trim()); }}>
              <CFormInput
                aria-label="Your question"
                placeholder="How many leave days do I have left?"
                maxLength={300}
                value={text}
                onChange={(e) => setText(e.target.value)}
              />
              <CButton type="submit" color="primary" disabled={busy || !text.trim()}>Ask</CButton>
            </form>
            <small className="d-block text-muted mt-2">
              Your question is sent to Google Gemini; the records in the answer are not. Do not type
              salaries, health or other private details.
            </small>
          </CCardBody>
        </CCard>
      )}
    </>
  );
}
