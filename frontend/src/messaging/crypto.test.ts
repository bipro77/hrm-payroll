import { describe, expect, it } from "vitest";
import {
  createIdentity, decryptFile, decryptMessage, deriveCallKey, encryptFile, encryptMessage,
  openIdentity, randomBytes, rewrapIdentity, safetyNumber, unwrapKey, wrapKey,
} from "./crypto";

// Fewer rounds than the real setting, to keep the tests quick.
const ROUNDS = 1000;

describe("end-to-end encryption", () => {
  it("opens the private key only with the right password", async () => {
    const { bundle } = await createIdentity("correct horse battery", ROUNDS);

    await expect(openIdentity(bundle, "correct horse battery")).resolves.toBeDefined();
    await expect(openIdentity(bundle, "wrong passphrase!!")).rejects.toThrow();
  });

  it("keeps the same key when the password changes", async () => {
    const original = await createIdentity("old password", ROUNDS);
    const raw = randomBytes(32);
    const context = { conversationId: 1, version: 1, recipientId: 2 };
    const peer = await createIdentity("peer password", ROUNDS);
    const wrapped = await wrapKey(raw, peer.privateKey, original.bundle.publicKey, context);

    const moved = await rewrapIdentity(original.bundle, "old password", "new password", ROUNDS);

    expect(moved.publicKey).toBe(original.bundle.publicKey);
    await expect(openIdentity(moved, "old password")).rejects.toThrow();
    const reopened = await openIdentity(moved, "new password");
    await expect(unwrapKey(wrapped, reopened, peer.bundle.publicKey, context)).resolves.toEqual(raw);
    await expect(rewrapIdentity(original.bundle, "wrong", "new password", ROUNDS)).rejects.toThrow();
  });

  it("gives the conversation key to its recipient and nobody else", async () => {
    const anna = await createIdentity("passphrase of anna", ROUNDS);
    const babul = await createIdentity("passphrase of babul", ROUNDS);
    const eve = await createIdentity("passphrase of eve", ROUNDS);
    const raw = randomBytes(32);
    const context = { conversationId: 1, version: 1, recipientId: 2 };

    const wrapped = await wrapKey(raw, anna.privateKey, babul.bundle.publicKey, context);

    await expect(unwrapKey(wrapped, babul.privateKey, anna.bundle.publicKey, context)).resolves.toEqual(raw);
    await expect(unwrapKey(wrapped, eve.privateKey, anna.bundle.publicKey, context)).rejects.toThrow();
    await expect(unwrapKey(wrapped, babul.privateKey, anna.bundle.publicKey, { ...context, version: 2 }))
      .rejects.toThrow();
  });

  it("refuses a message that was moved or given another author", async () => {
    const raw = randomBytes(32);
    const context = { conversationId: 1, senderId: 2, keyVersion: 1 };

    const sealed = await encryptMessage(raw, { t: "বেতন হয়েছে" }, context);

    await expect(decryptMessage(raw, sealed, context)).resolves.toEqual({ t: "বেতন হয়েছে" });
    await expect(decryptMessage(raw, sealed, { ...context, senderId: 3 })).rejects.toThrow();
    await expect(decryptMessage(raw, sealed, { ...context, conversationId: 9 })).rejects.toThrow();
  });

  it("encrypts files with a key of their own", async () => {
    const data = new Uint8Array([1, 2, 3, 4]);

    const sealed = await encryptFile(data.buffer);

    await expect(decryptFile(sealed.data.buffer, sealed.key, sealed.iv)).resolves.toEqual(data);
  });

  it("derives a different key for every call, the same for everyone in it", async () => {
    const raw = randomBytes(32);

    expect(new Uint8Array(await deriveCallKey(raw, 1))).toEqual(new Uint8Array(await deriveCallKey(raw, 1)));
    expect(new Uint8Array(await deriveCallKey(raw, 1))).not.toEqual(new Uint8Array(await deriveCallKey(raw, 2)));
  });

  it("shows both people the same safety number", async () => {
    expect(await safetyNumber("a", "b")).toBe(await safetyNumber("b", "a"));
    expect(await safetyNumber("a", "b")).not.toBe(await safetyNumber("a", "c"));
  });
});
