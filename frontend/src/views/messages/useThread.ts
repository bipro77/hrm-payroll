import { useCallback, useEffect, useRef, useState } from "react";
import * as api from "../../messaging/api";
import { useMessaging } from "../../messaging/context";
import { selfIn, type Me } from "../../messaging/conversationKeys";
import type { Conversation, Message } from "../../messaging/types";
import { decrypt, type ThreadMessage } from "./decrypt";

/** The decrypted messages of one conversation, kept current by the event stream. */
export function useThread(conversation: Conversation, me: Me) {
  const { subscribe } = useMessaging();
  const [messages, setMessages] = useState<Message[]>([]);
  const [shown, setShown] = useState<ThreadMessage[]>([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [typing, setTyping] = useState<number[]>([]);
  const oldest = useRef<number | undefined>(undefined);
  const id = conversation.id;

  const merge = useCallback((incoming: Message[]) => {
    setMessages((current) => {
      const byId = new Map(current.map((m) => [m.id, m]));
      incoming.forEach((m) => byId.set(m.id, m));
      return [...byId.values()].sort((a, b) => a.id - b.id);
    });
  }, []);

  useEffect(() => {
    oldest.current = messages[0]?.id;
  }, [messages]);

  const loadLatest = useCallback(async () => merge(await api.fetchMessages(id)), [id, merge]);

  const loadOlder = useCallback(async () => {
    const page = await api.fetchMessages(id, oldest.current);
    setHasOlder(page.length === 30);
    merge(page);
  }, [id, merge]);

  useEffect(() => {
    api.fetchMessages(id)
      .then((page) => {
        setHasOlder(page.length === 30);
        merge(page);
      })
      .catch(() => {});
    const timers = new Map<number, ReturnType<typeof setTimeout>>();
    const stop = subscribe((event) => {
      if (event.name === "ready") void loadLatest().catch(() => {});
      if (event.data.conversationId !== id) return;
      if (event.name === "message") {
        void loadLatest().catch(() => {});
        setTyping((ids) => ids.filter((x) => x !== event.data.senderId));
      }
      if (event.name === "message-changed" && event.data.messageId) {
        // It may be older than the latest page, so fetch the page that starts at it.
        void api.fetchMessages(id, event.data.messageId + 1).then(merge).catch(() => {});
      }
      const userId = event.data.userId;
      if (event.name === "typing" && userId) {
        clearTimeout(timers.get(userId));
        setTyping((ids) => (ids.includes(userId) ? ids : [...ids, userId]));
        timers.set(userId, setTimeout(() => setTyping((ids) => ids.filter((x) => x !== userId)), 4000));
      }
    });
    return () => {
      stop();
      timers.forEach(clearTimeout);
    };
  }, [id, subscribe, loadLatest, merge]);

  useEffect(() => {
    let cancelled = false;
    Promise.all(messages.map((m) => decrypt(conversation, me, m))).then((result) => {
      if (!cancelled) setShown(result);
    });
    return () => {
      cancelled = true;
    };
  }, [messages, conversation, me]);

  // Tell the others what has been seen, but only while the page is actually looked at.
  const newest = shown.at(-1)?.id;
  useEffect(() => {
    if (!newest) return;
    const report = () => {
      if (!document.hidden && newest > selfIn(conversation, me).lastReadMessageId) {
        api.markRead(id, newest).catch(() => {});
      }
    };
    report();
    document.addEventListener("visibilitychange", report);
    return () => document.removeEventListener("visibilitychange", report);
  }, [newest, conversation, me, id]);

  return { messages: shown, hasOlder, loadOlder, loadLatest, merge, typing };
}
