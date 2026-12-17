import * as api from "./api";
import { clearKeyCache } from "./conversationKeys";
import { rewrapIdentity } from "./crypto";
import { forgetPassword } from "./handoff";
import { forgetIdentity } from "./keyStore";
import { disablePush } from "./push";

/**
 * Before the password changes: wraps the user's key under the new password, so messages stay
 * readable afterwards. Must run while still signed in, because changing the password signs
 * every session out. Returns a way to put the old wrapping back if the change then fails, or
 * null when there was nothing to carry over (no keys, or they were not under this password).
 */
export async function carryKeysToNewPassword(
  currentPassword: string, newPassword: string,
): Promise<(() => Promise<void>) | null> {
  try {
    const stored = await api.fetchKeys();
    if (!stored) return null;
    const rewrapped = await rewrapIdentity(stored, currentPassword, newPassword);
    await api.saveKeys(rewrapped);
    return async () => {
      await api.saveKeys(stored);
    };
  } catch {
    return null;
  }
}

/**
 * Run while still signed in, just before signing out, so nothing private stays on a shared
 * computer. Never blocks the sign-out.
 */
export async function endMessagingSession(username: string | null): Promise<void> {
  clearKeyCache();
  forgetPassword();
  await Promise.allSettled([
    disablePush(),
    username && typeof indexedDB !== "undefined" ? forgetIdentity(username) : Promise.resolve(),
  ]);
}
