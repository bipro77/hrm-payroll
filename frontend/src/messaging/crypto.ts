/**
 * End-to-end encryption, built only on the browser's Web Crypto.
 *
 * - Every user has an ECDH P-256 key pair. The private key is stored on the server only after being
 *   encrypted in the browser with a key derived from the user's sign-in password.
 *   Note: the server also sees that password at sign-in, so this protects stored data (a stolen
 *   database), not against a server that is itself malicious.
 * - Every conversation has a random AES-256 key, wrapped separately for each member.
 * - Messages, files and calls are protected with that key (calls through a key derived from it).
 */
import type { KeyBundle, MessagePayload } from "./types";

export const PBKDF2_ITERATIONS = 600_000;

type Bytes = Uint8Array<ArrayBuffer>;

const encoder = new TextEncoder();
const decoder = new TextDecoder();
const ECDH = { name: "ECDH", namedCurve: "P-256" } as const;

export function toBase64(data: ArrayBuffer | Uint8Array): string {
  const bytes = data instanceof Uint8Array ? data : new Uint8Array(data);
  let binary = "";
  for (let i = 0; i < bytes.length; i += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(binary);
}

export function fromBase64(text: string): Bytes {
  const binary = atob(text);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

export function randomBytes(length: number): Bytes {
  return crypto.getRandomValues(new Uint8Array(length));
}

async function aesKey(raw: Bytes): Promise<CryptoKey> {
  return crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);
}

async function seal(key: CryptoKey, data: Bytes, context: string) {
  const iv = randomBytes(12);
  const sealed = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: encoder.encode(context) }, key, data);
  return { iv: toBase64(iv), data: new Uint8Array(sealed) };
}

async function open(key: CryptoKey, data: Bytes, iv: string, context: string): Promise<Bytes> {
  const plain = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: fromBase64(iv), additionalData: encoder.encode(context) }, key, data);
  return new Uint8Array(plain);
}

// ── Identity ────────────────────────────────────────────────────────────────

async function passphraseKey(passphrase: string, salt: Bytes, iterations: number) {
  const material = await crypto.subtle.importKey(
    "raw", encoder.encode(passphrase.normalize("NFKC")), "PBKDF2", false, ["deriveKey"]);
  return crypto.subtle.deriveKey(
    { name: "PBKDF2", hash: "SHA-256", salt, iterations },
    material, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
}

/** Non-extractable: scripts can use it, but cannot read it out of the browser again. */
function importPrivateKey(pkcs8: Bytes) {
  return crypto.subtle.importKey("pkcs8", pkcs8, ECDH, false, ["deriveBits"]);
}

export async function createIdentity(passphrase: string, iterations = PBKDF2_ITERATIONS) {
  const pair = await crypto.subtle.generateKey(ECDH, true, ["deriveBits"]);
  const pkcs8 = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
  const publicKey = toBase64(await crypto.subtle.exportKey("spki", pair.publicKey));
  const salt = randomBytes(16);
  const wrapped = await seal(await passphraseKey(passphrase, salt, iterations), pkcs8, "identity");
  const bundle: KeyBundle = {
    publicKey,
    wrappedPrivateKey: toBase64(wrapped.data),
    salt: toBase64(salt),
    iv: wrapped.iv,
    iterations,
  };
  return { bundle, privateKey: await importPrivateKey(pkcs8) };
}

/** Throws when the passphrase is wrong. */
export async function openIdentity(bundle: KeyBundle, passphrase: string): Promise<CryptoKey> {
  const key = await passphraseKey(passphrase, fromBase64(bundle.salt), bundle.iterations);
  const pkcs8 = await open(key, fromBase64(bundle.wrappedPrivateKey), bundle.iv, "identity");
  return importPrivateKey(pkcs8);
}

/**
 * Wraps the same private key again under a new password, so a password change keeps the user's
 * messages readable. Throws when the old password is wrong.
 */
export async function rewrapIdentity(
  bundle: KeyBundle, oldPassword: string, newPassword: string, iterations = PBKDF2_ITERATIONS,
): Promise<KeyBundle> {
  const oldKey = await passphraseKey(oldPassword, fromBase64(bundle.salt), bundle.iterations);
  const pkcs8 = await open(oldKey, fromBase64(bundle.wrappedPrivateKey), bundle.iv, "identity");
  const salt = randomBytes(16);
  const wrapped = await seal(await passphraseKey(newPassword, salt, iterations), pkcs8, "identity");
  return {
    publicKey: bundle.publicKey,
    wrappedPrivateKey: toBase64(wrapped.data),
    salt: toBase64(salt),
    iv: wrapped.iv,
    iterations,
  };
}

/** A short number two people can compare to be sure nobody swapped their keys. */
export async function safetyNumber(publicKeyA: string, publicKeyB: string): Promise<string> {
  const [first, second] = [publicKeyA, publicKeyB].sort();
  const digest = new Uint8Array(
    await crypto.subtle.digest("SHA-256", encoder.encode(`${first}|${second}`)));
  const groups: string[] = [];
  for (let i = 0; i < 24; i += 4) {
    const value = new DataView(digest.buffer).getUint32(i);
    groups.push(String(value % 100_000).padStart(5, "0"));
  }
  return groups.join(" ");
}

// ── Conversation keys ───────────────────────────────────────────────────────

async function pairKey(privateKey: CryptoKey, peerPublicKey: string, context: string) {
  const peer = await crypto.subtle.importKey("spki", fromBase64(peerPublicKey), ECDH, false, []);
  const shared = await crypto.subtle.deriveBits({ name: "ECDH", public: peer }, privateKey, 256);
  const material = await crypto.subtle.importKey("raw", shared, "HKDF", false, ["deriveKey"]);
  return crypto.subtle.deriveKey(
    { name: "HKDF", hash: "SHA-256", salt: new Uint8Array(32), info: encoder.encode(context) },
    material, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
}

export interface KeyContext {
  conversationId: number;
  version: number;
  recipientId: number;
}

const wrapContext = (c: KeyContext) => `conversation-key:${c.conversationId}:${c.version}:${c.recipientId}`;

export async function wrapKey(raw: Bytes, privateKey: CryptoKey, recipientPublicKey: string, context: KeyContext) {
  const label = wrapContext(context);
  const sealed = await seal(await pairKey(privateKey, recipientPublicKey, label), raw, label);
  return { wrappedKey: toBase64(sealed.data), iv: sealed.iv };
}

export async function unwrapKey(
  wrapped: { wrappedKey: string; iv: string },
  privateKey: CryptoKey,
  senderPublicKey: string,
  context: KeyContext,
): Promise<Bytes> {
  const label = wrapContext(context);
  return open(await pairKey(privateKey, senderPublicKey, label), fromBase64(wrapped.wrappedKey), wrapped.iv, label);
}

// ── Messages, files, calls ──────────────────────────────────────────────────

export interface MessageContext {
  conversationId: number;
  senderId: number;
  keyVersion: number;
}

/** Binds the ciphertext to where it belongs, so the server cannot move it or change its author. */
const messageContext = (c: MessageContext) => `message:${c.conversationId}:${c.senderId}:${c.keyVersion}`;

export async function encryptMessage(raw: Bytes, payload: MessagePayload, context: MessageContext) {
  const sealed = await seal(await aesKey(raw), encoder.encode(JSON.stringify(payload)), messageContext(context));
  return { iv: sealed.iv, ciphertext: toBase64(sealed.data) };
}

export async function decryptMessage(
  raw: Bytes,
  message: { iv: string; ciphertext: string },
  context: MessageContext,
): Promise<MessagePayload> {
  const plain = await open(await aesKey(raw), fromBase64(message.ciphertext), message.iv, messageContext(context));
  return JSON.parse(decoder.decode(plain)) as MessagePayload;
}

/** Each file gets its own key, which travels inside the encrypted message. */
export async function encryptFile(data: ArrayBuffer) {
  const raw = randomBytes(32);
  const sealed = await seal(await aesKey(raw), new Uint8Array(data), "attachment");
  return { data: sealed.data, key: toBase64(raw), iv: sealed.iv };
}

export async function decryptFile(data: ArrayBuffer, key: string, iv: string): Promise<Bytes> {
  return open(await aesKey(fromBase64(key)), new Uint8Array(data), iv, "attachment");
}

export async function deriveCallKey(raw: Bytes, callId: number): Promise<ArrayBuffer> {
  const material = await crypto.subtle.importKey("raw", raw, "HKDF", false, ["deriveBits"]);
  return crypto.subtle.deriveBits(
    { name: "HKDF", hash: "SHA-256", salt: new Uint8Array(32), info: encoder.encode(`call:${callId}`) },
    material, 256);
}
