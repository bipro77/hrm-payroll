import { createContext, useContext } from "react";
import type { Me } from "./conversationKeys";
import type { Call, Conversation, RealtimeEvent } from "./types";

/** setup: no keys yet. locked: keys exist, but could not be opened with the password at hand. */
export type SecureStatus = "loading" | "setup" | "locked" | "ready" | "error";

export interface MessagingApi {
  status: SecureStatus;
  me: Me | null;
  /** Why the keys could not be opened or created by themselves at sign-in, if they could not. */
  autoError: string | null;
  conversations: Conversation[];
  unread: number;
  /** Puts a freshly fetched conversation in the list. */
  update: (conversation: Conversation) => void;
  reload: () => Promise<void>;
  /** Creates new keys locked with the sign-in password. */
  setUp: (password: string) => Promise<void>;
  /** Opens existing keys with the sign-in password they were locked with. */
  unlock: (password: string) => Promise<void>;
  subscribe: (listener: (event: RealtimeEvent) => void) => () => void;
  startCall: (conversationId: number, video: boolean) => Promise<void>;
  joinCall: (call: Call) => Promise<void>;
}

const unavailable = () => Promise.reject(new Error("Messaging is not available here"));

export const MessagingContext = createContext<MessagingApi>({
  status: "loading",
  me: null,
  autoError: null,
  conversations: [],
  unread: 0,
  update: () => {},
  reload: unavailable,
  setUp: unavailable,
  unlock: unavailable,
  subscribe: () => () => {},
  startCall: unavailable,
  joinCall: unavailable,
});

export const useMessaging = () => useContext(MessagingContext);
