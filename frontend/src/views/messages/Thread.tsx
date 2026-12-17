import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from "react";
import { Link } from "react-router-dom";
import { CAlert, CButton, CFormTextarea } from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { useToast } from "../../components/toast-context";
import * as api from "../../messaging/api";
import { useMessaging } from "../../messaging/context";
import { acceptKeys, changedKeys, currentKey, type Me } from "../../messaging/conversationKeys";
import { encryptFile, encryptMessage } from "../../messaging/crypto";
import type { Conversation, Member, MessagePayload } from "../../messaging/types";
import Attachment from "./Attachment";
import DetailsModal from "./DetailsModal";
import { titleOf } from "./conversationTitle";
import type { ThreadMessage } from "./decrypt";
import { useThread } from "./useThread";

const MAX_FILE_BYTES = 5 * 1024 * 1024;

const time = (value: string) =>
  new Date(value).toLocaleString([], { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

interface Props {
  conversation: Conversation;
  me: Me;
  onClosed: () => void;
}

export default function Thread({ conversation, me, onClosed }: Props) {
  const toast = useToast();
  const { update, startCall } = useMessaging();
  const { messages, hasOlder, loadOlder, loadLatest, merge, typing } = useThread(conversation, me);
  const [text, setText] = useState("");
  const [editing, setEditing] = useState<ThreadMessage | null>(null);
  const [busy, setBusy] = useState(false);
  const [changed, setChanged] = useState<Member[]>([]);
  const [details, setDetails] = useState(false);
  const lastTyping = useRef(0);
  const list = useRef<HTMLDivElement>(null);
  const file = useRef<HTMLInputElement>(null);
  const self = conversation.members.find((m) => m.username === me.username);
  const title = titleOf(conversation, me.username);

  useEffect(() => {
    let cancelled = false;
    changedKeys(conversation, me)
      .then((members) => {
        if (!cancelled) setChanged(members);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [conversation, me]);

  const newest = messages.at(-1)?.id;
  useEffect(() => {
    if (list.current) list.current.scrollTop = list.current.scrollHeight;
  }, [newest]);

  const fail = (fallback: string) => (error: unknown) =>
    toast.error(getApiErrorMessage(error, error instanceof Error ? error.message : fallback));

  /** Encrypts with the current key, creating a new one first if the members changed. */
  async function seal(payload: MessagePayload) {
    const key = await currentKey(conversation, me);
    if (key.conversation !== conversation) update(key.conversation);
    const sealed = await encryptMessage(key.raw, payload,
      { conversationId: conversation.id, senderId: self!.userId, keyVersion: key.version });
    return { keyVersion: key.version, ...sealed };
  }

  async function submit(event?: FormEvent) {
    event?.preventDefault();
    const value = text.trim();
    if (busy || (!value && !editing?.payload?.f)) return;
    setBusy(true);
    try {
      if (editing) {
        await api.editMessage(editing.id, await seal({ ...editing.payload!, t: value }));
        await loadLatest();
        setEditing(null);
      } else {
        merge([await api.sendMessage(conversation.id, await seal({ t: value }))]);
      }
      setText("");
    } catch (error) {
      fail("The message was not sent")(error);
    } finally {
      setBusy(false);
    }
  }

  async function sendFile(event: ChangeEvent<HTMLInputElement>) {
    const chosen = event.target.files?.[0];
    event.target.value = "";
    if (!chosen) return;
    if (chosen.size > MAX_FILE_BYTES) {
      toast.error("The file is larger than 5 MB");
      return;
    }
    setBusy(true);
    try {
      const encrypted = await encryptFile(await chosen.arrayBuffer());
      const attachmentId = await api.uploadAttachment(conversation.id, encrypted.data);
      const message = await seal({
        t: text.trim(),
        f: { name: chosen.name, type: chosen.type, size: chosen.size, key: encrypted.key, iv: encrypted.iv },
      });
      merge([await api.sendMessage(conversation.id, { ...message, attachmentId })]);
      setText("");
    } catch (error) {
      fail("The file was not sent")(error);
    } finally {
      setBusy(false);
    }
  }

  function typed(value: string) {
    setText(value);
    if (value && Date.now() - lastTyping.current > 3000) {
      lastTyping.current = Date.now();
      api.sendTyping(conversation.id).catch(() => {});
    }
  }

  const call = (video: boolean) => startCall(conversation.id, video).catch(fail("Could not start the call"));

  const others = conversation.members.filter((m) => m.userId !== self?.userId && m.active);
  const seenBy = (message: ThreadMessage) => others.filter((m) => m.lastReadMessageId >= message.id);
  const lastOwn = [...messages].reverse().find((m) => m.senderId === self?.userId && !m.deleted);
  const nameOf = (userId: number) =>
    conversation.members.find((m) => m.userId === userId)?.name ?? "Former member";

  return (
    <section className="thread card">
      <header className="card-header d-flex align-items-center gap-2">
        <Link to="/messages" className="d-md-none" aria-label="Back to conversations">←</Link>
        <div className="me-auto min-w-0">
          <div className="fw-semibold text-truncate">{title}</div>
          <div className="small text-body-secondary">
            {typing.length > 0 ? `${typing.map(nameOf).join(", ")} is typing…` : "End-to-end encrypted"}
          </div>
        </div>
        <CButton color="success" size="sm" variant="outline" onClick={() => call(false)}>Audio</CButton>
        <CButton color="success" size="sm" variant="outline" onClick={() => call(true)}>Video</CButton>
        <CButton color="secondary" size="sm" variant="outline" onClick={() => setDetails(true)}>Info</CButton>
      </header>

      {changed.length > 0 && (
        <CAlert color="warning" className="m-2">
          The security key of {changed.map((m) => m.name).join(", ")} changed, usually because they set up
          messaging again. Compare the safety number under Info before sending anything private.
          <div className="mt-2">
            <CButton color="warning" size="sm" onClick={() => acceptKeys(changed, me).then(() => setChanged([]))}>
              I have checked
            </CButton>
          </div>
        </CAlert>
      )}

      <div className="thread-messages" ref={list}>
        {hasOlder && (
          <CButton color="link" size="sm" className="d-block mx-auto"
            onClick={() => loadOlder().catch(fail("Could not load"))}>
            Load earlier messages
          </CButton>
        )}
        {messages.map((message) => {
          const mine = message.senderId === self?.userId;
          const seen = mine && message.id === lastOwn?.id ? seenBy(message) : [];
          return (
            <div key={message.id} className={`message${mine ? " mine" : ""}`}>
              {!mine && conversation.type === "GROUP" && (
                <div className="small fw-semibold">{nameOf(message.senderId)}</div>
              )}
              {message.deleted ? (
                <em>This message was deleted</em>
              ) : message.payload ? (
                <>
                  {message.payload.f && message.attachmentId && (
                    <Attachment conversationId={conversation.id} attachmentId={message.attachmentId}
                      file={message.payload.f} />
                  )}
                  <div className="message-text">{message.payload.t}</div>
                </>
              ) : (
                <em>This message cannot be decrypted on this device</em>
              )}
              <div className="message-meta">
                {time(message.createdAt)}
                {message.editedAt && !message.deleted && " · edited"}
                {seen.length > 0 && (conversation.type === "DIRECT"
                  ? " · seen"
                  : ` · seen by ${seen.map((m) => m.name).join(", ")}`)}
                {mine && !message.deleted && message.payload && (
                  <>
                    <button type="button" onClick={() => { setEditing(message); setText(message.payload!.t); }}>
                      Edit
                    </button>
                    <button type="button" onClick={() => {
                      if (window.confirm("Delete this message for everyone?")) {
                        api.deleteMessage(message.id).then(loadLatest).catch(fail("Could not delete"));
                      }
                    }}>
                      Delete
                    </button>
                  </>
                )}
              </div>
            </div>
          );
        })}
        {messages.length === 0 && <p className="text-center text-body-secondary mt-4">No messages yet.</p>}
      </div>

      <form className="card-footer" onSubmit={submit}>
        {editing && (
          <div className="small mb-1">
            Editing a message.{" "}
            <CButton color="link" size="sm" className="p-0 align-baseline"
              onClick={() => { setEditing(null); setText(""); }}>
              Cancel
            </CButton>
          </div>
        )}
        <div className="d-flex gap-2 align-items-end">
          <input ref={file} type="file" hidden onChange={sendFile} aria-label="Attach a file" />
          <CButton color="secondary" variant="outline" disabled={busy || !!editing}
            onClick={() => file.current?.click()}>
            Attach
          </CButton>
          <CFormTextarea
            aria-label="Message" rows={1} maxLength={4000} placeholder="Write a message" value={text}
            onChange={(e) => typed(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing) {
                e.preventDefault();
                void submit();
              }
            }}
          />
          <CButton type="submit" color="primary" disabled={busy || (!text.trim() && !editing?.payload?.f)}>
            {editing ? "Save" : "Send"}
          </CButton>
        </div>
      </form>

      {details && (
        <DetailsModal conversation={conversation} me={me} onClose={() => setDetails(false)}
          onLeft={() => { setDetails(false); onClosed(); }} />
      )}
    </section>
  );
}
