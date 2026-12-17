import { beforeEach, describe, expect, it, vi } from "vitest";
import type { AuthResponse } from "./types";

const SESSION_KEY = "hrm.auth.session";

const loginResponse: AuthResponse = {
  token: "access-token-123",
  tokenType: "Bearer",
  expiresIn: 900,
  username: "hr.manager",
  role: "HR_MANAGER",
  mustChangePassword: false,
};

// authStorage keeps its token in module state, so each test loads a fresh copy.
async function freshStorage() {
  vi.resetModules();
  return import("./authStorage");
}

describe("authStorage", () => {
  beforeEach(() => {
    localStorage.clear();
    vi.useRealTimers();
  });

  it("starts logged out", async () => {
    const storage = await freshStorage();
    expect(storage.isAuthenticated()).toBe(false);
    expect(storage.getAccessToken()).toBeNull();
    expect(storage.getRole()).toBeNull();
  });

  it("keeps the access token in memory only, never in localStorage", async () => {
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);

    expect(storage.getAccessToken()).toBe("access-token-123");
    expect(localStorage.getItem(SESSION_KEY)).not.toContain("access-token-123");
  });

  it("stores only non-sensitive session details", async () => {
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);

    const stored = JSON.parse(localStorage.getItem(SESSION_KEY) as string);
    expect(Object.keys(stored).sort()).toEqual(["expiresAt", "mustChangePassword", "role", "username"]);
    expect(stored.username).toBe("hr.manager");
    expect(stored.role).toBe("HR_MANAGER");
  });

  it("reports the user as authenticated after login", async () => {
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);

    expect(storage.isAuthenticated()).toBe(true);
    expect(storage.getUsername()).toBe("hr.manager");
    expect(storage.getRole()).toBe("HR_MANAGER");
  });

  it("is not authenticated after a page reload, because the token is gone", async () => {
    const first = await freshStorage();
    first.saveAuthSession(loginResponse);

    const afterReload = await freshStorage();
    expect(afterReload.getAccessToken()).toBeNull();
    expect(afterReload.isAuthenticated()).toBe(false);
    // The session details survive, so the app can ask the server for a new token.
    expect(afterReload.getUsername()).toBe("hr.manager");
  });

  it("drops a session whose time has run out", async () => {
    vi.useFakeTimers();
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);

    vi.advanceTimersByTime((loginResponse.expiresIn + 1) * 1000);

    expect(storage.getAuthSession()).toBeNull();
    expect(storage.isAuthenticated()).toBe(false);
  });

  it("ignores a stored session that has already expired", async () => {
    localStorage.setItem(
      SESSION_KEY,
      JSON.stringify({ username: "old", role: "EMPLOYEE", expiresAt: Date.now() - 1000 }),
    );
    const storage = await freshStorage();
    expect(storage.getAuthSession()).toBeNull();
  });

  it("recovers from corrupted stored data", async () => {
    localStorage.setItem(SESSION_KEY, "{not json");
    const storage = await freshStorage();

    expect(storage.getAuthSession()).toBeNull();
    expect(localStorage.getItem(SESSION_KEY)).toBeNull();
  });

  it("extends the session when the access token is refreshed", async () => {
    vi.useFakeTimers();
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);

    vi.advanceTimersByTime(800 * 1000);
    storage.updateAccessToken("new-token", 900);

    vi.advanceTimersByTime(200 * 1000); // past the original expiry
    expect(storage.getAccessToken()).toBe("new-token");
    expect(storage.isAuthenticated()).toBe(true);
  });

  it("clears everything on logout", async () => {
    const storage = await freshStorage();
    storage.saveAuthSession(loginResponse);
    storage.clearAuthSession();

    expect(storage.isAuthenticated()).toBe(false);
    expect(storage.getAccessToken()).toBeNull();
    expect(localStorage.getItem(SESSION_KEY)).toBeNull();
  });
});
