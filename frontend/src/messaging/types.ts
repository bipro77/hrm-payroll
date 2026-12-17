export interface KeyBundle {
  publicKey: string;
  wrappedPrivateKey: string;
  salt: string;
  iv: string;
  iterations: number;
}

export interface Contact {
  id: number;
  username: string;
  name: string;
  publicKey: string | null;
}

export interface Member {
  userId: number;
  username: string;
  name: string;
  publicKey: string | null;
  lastReadMessageId: number;
  active: boolean;
}

export interface WrappedKey {
  keyVersion: number;
  senderId: number;
  senderPublicKey: string;
  wrappedKey: string;
  iv: string;
}

export interface Message {
  id: number;
  conversationId: number;
  senderId: number;
  keyVersion: number;
  iv: string | null;
  ciphertext: string | null;
  attachmentId: string | null;
  createdAt: string;
  editedAt: string | null;
  deleted: boolean;
}

export interface Conversation {
  id: number;
  type: "DIRECT" | "GROUP";
  name: string | null;
  createdBy: number;
  keyVersion: number;
  needsRekey: boolean;
  unread: number;
  lastMessageAt: string;
  members: Member[];
  keys: WrappedKey[];
  lastMessage: Message | null;
}

/** What is inside a message once decrypted. The server never sees this. */
export interface MessagePayload {
  t: string;
  f?: { name: string; type: string; size: number; key: string; iv: string };
}

export type ParticipantStatus = "INVITED" | "JOINED" | "DECLINED" | "LEFT" | "MISSED";

export interface Call {
  id: number;
  conversationId: number;
  title: string;
  group: boolean;
  video: boolean;
  status: "RINGING" | "ONGOING" | "ENDED";
  startedBy: number;
  keyVersion: number;
  createdAt: string;
  answeredAt: string | null;
  endedAt: string | null;
  participants: { userId: number; name: string; status: ParticipantStatus }[];
}

export interface JoinResponse {
  call: Call;
  url: string;
  token: string;
}

export interface RealtimeEvent {
  name: string;
  data: { conversationId?: number; messageId?: number; userId?: number; senderId?: number; callId?: number };
}
