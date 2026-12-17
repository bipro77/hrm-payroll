import API from "../api/axios";
import type { Call, Contact, Conversation, JoinResponse, KeyBundle, Message } from "./types";

const BASE = "/messaging";

export const fetchKeys = async () => {
  const response = await API.get<KeyBundle | "">(`${BASE}/keys/me`);
  return response.status === 204 || !response.data ? null : response.data;
};
export const saveKeys = (bundle: KeyBundle) => API.put(`${BASE}/keys/me`, bundle);

export const fetchContacts = async () => (await API.get<Contact[]>(`${BASE}/contacts`)).data;

export const fetchConversations = async () =>
  (await API.get<Conversation[]>(`${BASE}/conversations`)).data;

export const fetchConversation = async (id: number) =>
  (await API.get<Conversation>(`${BASE}/conversations/${id}`)).data;

export const createConversation = async (type: "DIRECT" | "GROUP", memberIds: number[], name?: string) =>
  (await API.post<Conversation>(`${BASE}/conversations`, { type, memberIds, name })).data;

export const renameConversation = (id: number, name: string) =>
  API.put(`${BASE}/conversations/${id}/name`, { name });

export const addMembers = (id: number, memberIds: number[]) =>
  API.post(`${BASE}/conversations/${id}/members`, { memberIds });

export const removeMember = (id: number, userId: number) =>
  API.delete(`${BASE}/conversations/${id}/members/${userId}`);

export const rotateKey = async (
  id: number,
  keyVersion: number,
  keys: { userId: number; publicKey: string; wrappedKey: string; iv: string }[],
) => (await API.post<Conversation>(`${BASE}/conversations/${id}/keys`, { keyVersion, keys })).data;

export const fetchMessages = async (id: number, before?: number) =>
  (await API.get<Message[]>(`${BASE}/conversations/${id}/messages`, { params: { before, limit: 30 } })).data;

export interface OutgoingMessage {
  keyVersion: number;
  iv: string;
  ciphertext: string;
  attachmentId?: string | null;
}

export const sendMessage = async (id: number, message: OutgoingMessage) =>
  (await API.post<Message>(`${BASE}/conversations/${id}/messages`, message)).data;

export const editMessage = (messageId: number, message: OutgoingMessage) =>
  API.put(`${BASE}/messages/${messageId}`, message);

export const deleteMessage = (messageId: number) => API.delete(`${BASE}/messages/${messageId}`);

export const markRead = (id: number, messageId: number) =>
  API.put(`${BASE}/conversations/${id}/read`, { messageId });

export const sendTyping = (id: number) => API.post(`${BASE}/conversations/${id}/typing`);

export const uploadAttachment = async (id: number, data: Uint8Array<ArrayBuffer>) =>
  (await API.post<{ id: string }>(`${BASE}/conversations/${id}/attachments`, new Blob([data]), {
    headers: { "Content-Type": "application/octet-stream" },
    timeout: 120_000,
  })).data.id;

export const downloadAttachment = async (id: number, attachmentId: string) =>
  (await API.get<ArrayBuffer>(`${BASE}/conversations/${id}/attachments/${attachmentId}`, {
    responseType: "arraybuffer",
    timeout: 120_000,
  })).data;

export const startCall = async (conversationId: number, video: boolean) =>
  (await API.post<JoinResponse>("/calls", { conversationId, video })).data;
export const joinCall = async (callId: number) =>
  (await API.post<JoinResponse>(`/calls/${callId}/join`)).data;
export const declineCall = (callId: number) => API.post(`/calls/${callId}/decline`);
export const leaveCall = (callId: number) => API.post(`/calls/${callId}/leave`);
export const fetchLiveCalls = async () => (await API.get<Call[]>("/calls/live")).data;
export const fetchCallHistory = async (page: number) =>
  (await API.get<{ content: Call[]; totalPages: number }>("/calls", { params: { page, size: 20 } })).data;
