import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { getApiErrorMessage } from "../api/errors";
import { getAccessToken, getUsername } from "../auth/authStorage";
import { useToast } from "../components/toast-context";
import IncomingCall from "../views/calls/IncomingCall";
import * as api from "./api";
import { MessagingContext, type MessagingApi, type SecureStatus } from "./context";
import { clearKeyCache, currentKey, keyFor, type Me } from "./conversationKeys";
import { createIdentity, deriveCallKey, openIdentity } from "./crypto";
import { openEventStream } from "./events";
import { forgetPassword, peekPassword } from "./handoff";
import { loadIdentity, saveIdentity } from "./keyStore";
import { startRinging, stopRinging, unlockAudio } from "./ring";
import type { Call, Conversation, JoinResponse, KeyBundle, RealtimeEvent } from "./types";

// The media library is large; it is downloaded only when a call starts.
const CallScreen = lazy(() => import("../views/calls/CallScreen"));

interface ActiveCall extends JoinResponse {
  key: ArrayBuffer;
}

export default function MessagingProvider({ children }: { children: ReactNode }) {
  const toast = useToast();
  const [status, setStatus] = useState<SecureStatus>("loading");
  const [me, setMe] = useState<Me | null>(null);
  const [autoError, setAutoError] = useState<string | null>(null);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [liveCalls, setLiveCalls] = useState<Call[]>([]);
  const [dismissed, setDismissed] = useState<number[]>([]);
  const [activeCall, setActiveCall] = useState<ActiveCall | null>(null);
  const listeners = useRef(new Set<(event: RealtimeEvent) => void>());
  const bundle = useRef<KeyBundle | null>(null);
  const activeRef = useRef<ActiveCall | null>(null);
  const notified = useRef(new Set<number>());

  useEffect(() => {
    activeRef.current = activeCall;
  }, [activeCall]);

  const reload = useCallback(async () => {
    setConversations(await api.fetchConversations());
  }, []);

  const refreshCalls = useCallback(async () => {
    const calls = await api.fetchLiveCalls();
    setLiveCalls(calls);
    const active = activeRef.current;
    if (active && !calls.some((c) => c.id === active.call.id)) {
      setActiveCall(null);
      toast.success("The call has ended");
    }
  }, [toast]);

  const setUp = useCallback(async (password: string) => {
    const username = getUsername();
    if (!username) throw new Error("Sign in again");
    const identity = await createIdentity(password);
    await api.saveKeys(identity.bundle);
    const local = { privateKey: identity.privateKey, publicKey: identity.bundle.publicKey };
    await saveIdentity(username, local);
    bundle.current = identity.bundle;
    clearKeyCache();
    setMe({ username, ...local });
    setStatus("ready");
    // The list is not part of having keys. If it cannot be fetched now, the page shows that on its
    // own; it must not send the user back to the key screen.
    reload().catch(() => {});
  }, [reload]);

  const unlock = useCallback(async (password: string) => {
    const username = getUsername();
    if (!username || !bundle.current) throw new Error("Sign in again");
    let privateKey: CryptoKey;
    try {
      privateKey = await openIdentity(bundle.current, password);
    } catch {
      throw new Error("That is not the password these messages were locked with");
    }
    const local = { privateKey, publicKey: bundle.current.publicKey };
    await saveIdentity(username, local);
    setMe({ username, ...local });
    setStatus("ready");
  }, []);

  // Keys: normally opened or created automatically with the password just used to sign in. The
  // user is only asked when that password is not at hand (a page reload in a browser without the
  // key) or no longer fits (the password was reset).
  useEffect(() => {
    let cancelled = false;
    (async () => {
      const username = getUsername();
      const password = peekPassword();
      try {
        const stored = await api.fetchKeys();
        bundle.current = stored;
        if (cancelled) return;
        if (!username) {
          setStatus("setup");
          return;
        }
        const local = stored ? await loadIdentity(username) : null;
        if (cancelled) return;
        if (stored && local && local.publicKey === stored.publicKey) {
          setMe({ username, ...local });
          setStatus("ready");
        } else if (password) {
          try {
            await (stored ? unlock(password) : setUp(password));
          } catch (err) {
            if (!cancelled) {
              setAutoError(getApiErrorMessage(err, err instanceof Error ? err.message : "Something went wrong"));
              setStatus(stored ? "locked" : "setup");
            }
          }
        } else {
          setStatus(stored ? "locked" : "setup");
        }
        if (!cancelled) forgetPassword();
      } catch {
        if (!cancelled) setStatus("error");
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [setUp, unlock]);

  useEffect(() => {
    const refresh = () => {
      reload().catch(() => {});
      refreshCalls().catch(() => {});
    };
    refresh();
    return openEventStream((event) => {
      // "ready" follows every reconnect, when events may have been missed.
      if (event.name === "ready") refresh();
      else if (event.name === "call") refreshCalls().catch(() => {});
      // Typing and notifications say nothing about the conversation list.
      else if (event.name !== "typing" && event.name !== "notification") reload().catch(() => {});
      listeners.current.forEach((listener) => listener(event));
    });
  }, [reload, refreshCalls]);

  useEffect(() => {
    window.addEventListener("pointerdown", unlockAudio, { once: true });
    return () => window.removeEventListener("pointerdown", unlockAudio);
  }, []);

  const incoming = useMemo(() => {
    const username = me?.username ?? getUsername();
    const myIds = new Set(
      conversations.flatMap((c) => c.members).filter((m) => m.username === username).map((m) => m.userId));
    return liveCalls.find((call) =>
      !dismissed.includes(call.id) && call.id !== activeCall?.call.id && !activeCall
      && call.participants.some((p) => myIds.has(p.userId) && p.status === "INVITED"));
  }, [liveCalls, conversations, dismissed, activeCall, me]);

  useEffect(() => {
    if (!incoming) {
      stopRinging();
      return;
    }
    startRinging();
    if (document.hidden && !notified.current.has(incoming.id)
        && typeof Notification !== "undefined" && Notification.permission === "granted") {
      notified.current.add(incoming.id);
      try {
        new Notification("Incoming call", { body: incoming.title, tag: "call" });
      } catch {
        // Some mobile browsers only allow notifications from the service worker.
      }
    }
    return stopRinging;
  }, [incoming]);

  // Closing the tab hangs up.
  useEffect(() => {
    const hangUp = () => {
      const active = activeRef.current;
      if (!active) return;
      const base = import.meta.env.VITE_API_BASE_URL || "/api";
      void fetch(`${base}/calls/${active.call.id}/leave`, {
        method: "POST",
        headers: { Authorization: `Bearer ${getAccessToken()}` },
        keepalive: true,
      });
    };
    window.addEventListener("pagehide", hangUp);
    return () => window.removeEventListener("pagehide", hangUp);
  }, []);

  const enterCall = useCallback(async (response: JoinResponse) => {
    if (!me) throw new Error("Unlock secure messaging first");
    const conversation = await api.fetchConversation(response.call.conversationId);
    const raw = await keyFor(conversation, me, response.call.keyVersion);
    if (!raw) {
      await api.leaveCall(response.call.id);
      throw new Error("You joined after this call began and have no key for it. Ask to start a new call.");
    }
    setActiveCall({ ...response, key: await deriveCallKey(raw, response.call.id) });
  }, [me]);

  const startCall = useCallback(async (conversationId: number, video: boolean) => {
    if (!me) throw new Error("Unlock secure messaging first");
    if (activeRef.current) throw new Error("You are already in a call");
    // Makes sure every current member holds the key the call will be encrypted with.
    await currentKey(await api.fetchConversation(conversationId), me);
    await enterCall(await api.startCall(conversationId, video));
  }, [me, enterCall]);

  const joinCall = useCallback(async (call: Call) => {
    if (activeRef.current) throw new Error("You are already in a call");
    await enterCall(await api.joinCall(call.id));
  }, [enterCall]);

  const hangUp = useCallback(() => {
    const active = activeRef.current;
    setActiveCall(null);
    if (active) api.leaveCall(active.call.id).catch(() => {});
  }, []);

  const value = useMemo<MessagingApi>(() => ({
    status,
    me,
    autoError,
    conversations,
    unread: conversations.reduce((total, c) => total + c.unread, 0),
    update: (conversation) =>
      setConversations((list) => list.some((c) => c.id === conversation.id)
        ? list.map((c) => (c.id === conversation.id ? { ...conversation, unread: c.unread } : c))
        : [conversation, ...list]),
    reload,
    setUp,
    unlock,
    subscribe: (listener) => {
      listeners.current.add(listener);
      return () => {
        listeners.current.delete(listener);
      };
    },
    startCall,
    joinCall,
  }), [status, me, autoError, conversations, reload, setUp, unlock, startCall, joinCall]);

  return (
    <MessagingContext.Provider value={value}>
      {children}
      {incoming && (
        <IncomingCall
          call={incoming}
          locked={status !== "ready"}
          onAccept={() =>
            joinCall(incoming).catch((error) =>
              toast.error(getApiErrorMessage(error, error instanceof Error ? error.message : "Could not join")))}
          onDecline={() => {
            setDismissed((ids) => [...ids, incoming.id]);
            api.declineCall(incoming.id).catch(() => {});
          }}
        />
      )}
      {activeCall && (
        <Suspense fallback={null}>
          <CallScreen
            key={activeCall.call.id}
            call={activeCall.call}
            url={activeCall.url}
            token={activeCall.token}
            encryptionKey={activeCall.key}
            onLeave={hangUp}
          />
        </Suspense>
      )}
    </MessagingContext.Provider>
  );
}
