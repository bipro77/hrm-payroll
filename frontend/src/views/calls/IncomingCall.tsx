import { Link } from "react-router-dom";
import { CButton } from "@coreui/react";
import type { Call } from "../../messaging/types";
import "./calls.css";

interface Props {
  call: Call;
  locked: boolean;
  onAccept: () => void;
  onDecline: () => void;
}

export default function IncomingCall({ call, locked, onAccept, onDecline }: Props) {
  return (
    <div className="incoming-call card shadow" role="alertdialog" aria-label="Incoming call">
      <div className="card-body">
        <div className="fw-semibold">{call.title}</div>
        <div className="text-body-secondary mb-3">
          Incoming {call.group ? "group " : ""}{call.video ? "video" : "audio"} call
        </div>
        {locked && (
          <div className="small mb-2">
            <Link to="/messages">Unlock secure messaging</Link> to answer.
          </div>
        )}
        <div className="d-flex gap-2">
          <CButton color="success" className="flex-fill text-white" disabled={locked} onClick={onAccept}>
            Answer
          </CButton>
          <CButton color="danger" className="flex-fill text-white" onClick={onDecline}>
            Decline
          </CButton>
        </div>
      </div>
    </div>
  );
}
