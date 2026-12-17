import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { CBadge, CButton, CSpinner } from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { useToast } from "../../components/toast-context";
import * as api from "../../messaging/api";
import { useMessaging } from "../../messaging/context";
import type { Me } from "../../messaging/conversationKeys";
import { enablePush } from "../../messaging/push";
import type { Conversation } from "../../messaging/types";
import KeySetup from "./KeySetup";
import PeopleModal from "./PeopleModal";
import Thread from "./Thread";
import { titleOf } from "./conversationTitle";
import { decrypt } from "./decrypt";
import "./messages.css";

function Preview({ conversation, me }: { conversation: Conversation; me: Me }) {
  const [text, setText] = useState("");
  useEffect(() => {
    let cancelled = false;
    const last = conversation.lastMessage;
    if (!last) return;
    decrypt(conversation, me, last).then((message) => {
      if (cancelled) return;
      setText(message.deleted ? "Message deleted"
        : message.payload?.t || message.payload?.f?.name || "Encrypted message");
    });
    return () => {
      cancelled = true;
    };
  }, [conversation, me]);
  return <div className="small text-body-secondary text-truncate">{text}</div>;
}

export default function MessagesPage() {
  const { status, me, conversations, update } = useMessaging();
  const toast = useToast();
  const navigate = useNavigate();
  const selectedId = Number(useParams().conversationId) || null;
  const [creating, setCreating] = useState(false);
  const selected = conversations.find((c) => c.id === selectedId);

  if (status === "loading") return <div className="text-center py-5"><CSpinner color="primary" /></div>;
  if (status === "error") {
    return <p role="alert">Messaging could not be loaded. Check your connection and reload the page.</p>;
  }
  if (status !== "ready" || !me) return <KeySetup />;

  async function start(memberIds: number[], name: string) {
    const group = memberIds.length > 1;
    const conversation = await api.createConversation(group ? "GROUP" : "DIRECT", memberIds, group ? name : undefined);
    update(conversation);
    navigate(`/messages/${conversation.id}`);
  }

  const notifyMe = () =>
    enablePush()
      .then(toast.success)
      .catch((e) => toast.error(getApiErrorMessage(e, "Could not turn on notifications")));

  return (
    <div className={`messages${selected ? " has-selection" : ""}`}>
      <aside className="conversation-list card">
        <div className="card-header d-flex gap-2 align-items-center">
          <h1 className="h6 mb-0 me-auto">Messages</h1>
          <CButton size="sm" color="secondary" variant="outline" onClick={notifyMe}>Notify me</CButton>
          <CButton size="sm" color="primary" onClick={() => setCreating(true)}>New</CButton>
        </div>
        <div className="list-group list-group-flush overflow-auto">
          {conversations.map((c) => (
            <button key={c.id} type="button"
              className={`list-group-item list-group-item-action text-start${c.id === selectedId ? " active-conversation" : ""}`}
              onClick={() => navigate(`/messages/${c.id}`)}>
              <div className="d-flex justify-content-between gap-2">
                <span className="fw-semibold text-truncate">{titleOf(c, me.username)}</span>
                {c.unread > 0 && <CBadge color="primary" shape="rounded-pill">{c.unread}</CBadge>}
              </div>
              <Preview conversation={c} me={me} />
            </button>
          ))}
          {conversations.length === 0 && <p className="text-body-secondary p-3 mb-0">No conversations yet.</p>}
        </div>
      </aside>

      {selected ? (
        <Thread key={selected.id} conversation={selected} me={me} onClosed={() => navigate("/messages")} />
      ) : (
        <div className="thread card d-none d-md-flex align-items-center justify-content-center text-body-secondary">
          Choose a conversation, or start a new one.
        </div>
      )}

      {creating && (
        <PeopleModal title="New conversation" action="Start" nameable onClose={() => setCreating(false)} onSubmit={start} />
      )}
    </div>
  );
}
