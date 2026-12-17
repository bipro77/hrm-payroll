import { isAxiosError } from "axios";
import { fetchConversation, rotateKey } from "./api";
import { randomBytes, unwrapKey, wrapKey } from "./crypto";
import { loadPin, savePin } from "./keyStore";
import type { Conversation, Member } from "./types";

/** The signed-in user, as far as encryption is concerned. */
export interface Me {
  username: string;
  privateKey: CryptoKey;
  publicKey: string;
}

export type ConversationKeyBytes = Uint8Array<ArrayBuffer>;

const cache = new Map<string, ConversationKeyBytes>();

export function clearKeyCache(): void {
  cache.clear();
}

export function selfIn(conversation: Conversation, me: Me): Member {
  const self = conversation.members.find((m) => m.username === me.username);
  if (!self) throw new Error("You are not in this conversation");
  return self;
}

/** People whose public key differs from the one this browser saw before. New people are remembered. */
export async function changedKeys(conversation: Conversation, me: Me): Promise<Member[]> {
  const changed: Member[] = [];
  for (const member of conversation.members) {
    if (member.username === me.username || !member.publicKey) continue;
    const pinned = await loadPin(me.username, member.userId);
    if (!pinned) await savePin(me.username, member.userId, member.publicKey);
    else if (pinned !== member.publicKey) changed.push(member);
  }
  return changed;
}

export async function acceptKeys(members: Member[], me: Me): Promise<void> {
  for (const member of members) {
    if (member.publicKey) await savePin(me.username, member.userId, member.publicKey);
  }
}

/** The key of one version, or null if this user was never given it or cannot open it any more. */
export async function keyFor(conversation: Conversation, me: Me, version: number) {
  const cacheKey = `${me.publicKey}:${conversation.id}:${version}`;
  const cached = cache.get(cacheKey);
  if (cached) return cached;

  const wrapped = conversation.keys.find((k) => k.keyVersion === version);
  if (!wrapped) return null;
  try {
    const raw = await unwrapKey(wrapped, me.privateKey, wrapped.senderPublicKey, {
      conversationId: conversation.id,
      version,
      recipientId: selfIn(conversation, me).userId,
    });
    cache.set(cacheKey, raw);
    return raw;
  } catch {
    return null;
  }
}

/** The current key is used for sending only if a present member, with their known key, made it. */
function madeByAMember(conversation: Conversation, me: Me): boolean {
  const wrapped = conversation.keys.find((k) => k.keyVersion === conversation.keyVersion);
  if (!wrapped) return false;
  const sender = conversation.members.find((m) => m.userId === wrapped.senderId);
  if (!sender) return false;
  return wrapped.senderPublicKey === (sender.username === me.username ? me.publicKey : sender.publicKey);
}

async function createNewKey(conversation: Conversation, me: Me) {
  const version = conversation.keyVersion + 1;
  const raw = randomBytes(32);
  const keys = [];
  for (const member of conversation.members.filter((m) => m.active)) {
    const publicKey = member.username === me.username ? me.publicKey : member.publicKey;
    if (!publicKey) throw new Error(`${member.name} has not set up secure messaging`);
    const wrapped = await wrapKey(raw, me.privateKey, publicKey, {
      conversationId: conversation.id,
      version,
      recipientId: member.userId,
    });
    keys.push({ userId: member.userId, publicKey, ...wrapped });
  }
  const updated = await rotateKey(conversation.id, version, keys);
  cache.set(`${me.publicKey}:${conversation.id}:${version}`, raw);
  return { conversation: updated, version, raw };
}

/**
 * The key to send with, creating a new one when the members or their keys have changed. Refuses
 * while someone's changed key has not been acknowledged.
 */
export async function currentKey(conversation: Conversation, me: Me, retried = false): Promise<{
  conversation: Conversation;
  version: number;
  raw: ConversationKeyBytes;
}> {
  const changed = await changedKeys(conversation, me);
  if (changed.length > 0) {
    throw new Error(`The security key of ${changed.map((m) => m.name).join(", ")} changed. Check it first.`);
  }
  if (!conversation.needsRekey && madeByAMember(conversation, me)) {
    const raw = await keyFor(conversation, me, conversation.keyVersion);
    if (raw) return { conversation, version: conversation.keyVersion, raw };
  }
  try {
    return await createNewKey(conversation, me);
  } catch (error) {
    // Someone else changed the key or the members at the same moment: look again, once.
    if (!retried && isAxiosError(error) && error.response?.status === 409) {
      return currentKey(await fetchConversation(conversation.id), me, true);
    }
    throw error;
  }
}
