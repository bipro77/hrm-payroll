import { keyFor, type Me } from "../../messaging/conversationKeys";
import { decryptMessage } from "../../messaging/crypto";
import type { Conversation, Message, MessagePayload } from "../../messaging/types";

export interface ThreadMessage extends Message {
  /** Null when deleted, or when this browser cannot decrypt it. */
  payload: MessagePayload | null;
}

export async function decrypt(conversation: Conversation, me: Me, message: Message): Promise<ThreadMessage> {
  if (!message.iv || !message.ciphertext) return { ...message, payload: null };
  const raw = await keyFor(conversation, me, message.keyVersion);
  if (!raw) return { ...message, payload: null };
  try {
    const payload = await decryptMessage(raw, { iv: message.iv, ciphertext: message.ciphertext }, {
      conversationId: message.conversationId,
      senderId: message.senderId,
      keyVersion: message.keyVersion,
    });
    return { ...message, payload };
  } catch {
    return { ...message, payload: null };
  }
}
