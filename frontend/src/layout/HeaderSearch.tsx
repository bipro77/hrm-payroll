import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { CButton, CFormInput, CSpinner } from "@coreui/react";
import { cilSearch } from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import API from "../api/axios";
import { getApiErrorMessage } from "../api/errors";
import ChatAnswer, { type Answer } from "../views/chat/ChatAnswer";

interface Exchange {
  question: string;
  reply?: Answer;
  error?: string;
}

/**
 * Chat search in the header, so a question can be asked without leaving the page. It shows the
 * latest answer only, and is absent while the server has no AI. Small screens get a link to the
 * full page instead.
 */
export default function HeaderSearch() {
  const [available, setAvailable] = useState(false);
  const [examples, setExamples] = useState<string[]>([]);
  const [text, setText] = useState("");
  const [open, setOpen] = useState(false);
  const [exchange, setExchange] = useState<Exchange | null>(null);
  const [busy, setBusy] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let cancelled = false;
    API.get<{ available: boolean; examples: string[] }>("/chat")
      .then((res) => {
        if (cancelled) return;
        setAvailable(res.data.available === true);
        setExamples(res.data.examples ?? []);
      })
      .catch(() => {
        // The header works without the search.
      });
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    if (!available) return;
    const onKey = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        input.current?.focus();
        setOpen(true);
      }
    };
    const onPointer = (event: MouseEvent) => {
      if (!box.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("keydown", onKey);
    document.addEventListener("mousedown", onPointer);
    return () => {
      document.removeEventListener("keydown", onKey);
      document.removeEventListener("mousedown", onPointer);
    };
  }, [available]);

  if (!available) return null;

  const ask = async (question: string) => {
    if (!question || busy) return;
    setBusy(true);
    setOpen(true);
    setText("");
    setExchange({ question });
    input.current?.focus();
    try {
      const res = await API.post<Answer>("/chat", { question });
      setExchange({ question, reply: res.data });
    } catch (err) {
      setExchange({ question, error: getApiErrorMessage(err, "Could not answer that. Please try again.") });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Link to="/ask" className="d-lg-none text-body-secondary p-2" aria-label="Ask PayCore">
        <CIcon icon={cilSearch} />
      </Link>

      <div
        ref={box}
        className="d-none d-lg-block position-relative flex-grow-1 mx-4"
        style={{ maxWidth: "32rem" }}
        onBlur={(e) => {
          // Tabbing away closes the panel; moving inside it does not.
          if (e.relatedTarget && !e.currentTarget.contains(e.relatedTarget as Node)) setOpen(false);
        }}
        onKeyDown={(e) => { if (e.key === "Escape") setOpen(false); }}
      >
        <form onSubmit={(e) => { e.preventDefault(); ask(text.trim()); }}>
          <CFormInput
            ref={input}
            type="search"
            aria-label="Ask PayCore"
            placeholder="Ask PayCore (Ctrl + K)"
            autoComplete="off"
            maxLength={300}
            value={text}
            onFocus={() => setOpen(true)}
            onClick={() => setOpen(true)}
            onChange={(e) => { setText(e.target.value); setOpen(true); }}
          />
        </form>

        {open && (
          <div
            className="position-absolute start-0 end-0 mt-1 p-3 bg-body border rounded shadow overflow-auto"
            style={{ zIndex: 1050, maxHeight: "70vh" }}
          >
            {!exchange && (
              <div className="d-flex flex-column align-items-start gap-2">
                <div className="small text-muted">Try asking</div>
                {examples.map((example) => (
                  <CButton key={example} color="primary" variant="outline" size="sm"
                    onClick={() => ask(example)}>
                    {example}
                  </CButton>
                ))}
              </div>
            )}

            {exchange && (
              <div aria-live="polite">
                <div className="fw-semibold mb-1">{exchange.question}</div>
                {!exchange.reply && !exchange.error && <CSpinner size="sm" />}
                {exchange.error && <div className="text-danger" role="alert">{exchange.error}</div>}
                {exchange.reply && <ChatAnswer reply={exchange.reply} onOpen={() => setOpen(false)} />}
              </div>
            )}

            <small className="d-block text-muted mt-2">
              Your question is sent to Google Gemini; the records in the answer are not.
            </small>
          </div>
        )}
      </div>
    </>
  );
}
