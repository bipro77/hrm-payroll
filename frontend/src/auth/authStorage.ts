import type { AuthResponse, AuthSession } from "./types";

const STORAGE_KEY = "hrm.auth.session";

let sessionCache: AuthSession | null = readSession();

function readSession(): AuthSession | null {
  const raw = localStorage.getItem(STORAGE_KEY);

  if (!raw) {
    return null;
  }

  try {
    const session = JSON.parse(raw) as AuthSession;
    return session.expiresAt > Date.now() ? session : null;
  } catch {
    localStorage.removeItem(STORAGE_KEY);
    return null;
  }
}

export function saveAuthSession(response: AuthResponse) {
  const session: AuthSession = {
    token: response.token,
    username: response.username,
    role: response.role,
    expiresAt: Date.now() + response.expiresIn * 1000,
  };

  sessionCache = session;
  localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
}

export function getAuthSession() {
  if (sessionCache && sessionCache.expiresAt > Date.now()) {
    return sessionCache;
  }

  sessionCache = readSession();
  return sessionCache;
}

export function getAccessToken() {
  return getAuthSession()?.token ?? null;
}

export function clearAuthSession() {
  sessionCache = null;
  localStorage.removeItem(STORAGE_KEY);
  localStorage.removeItem("token");
}

export function isAuthenticated() {
  return Boolean(getAccessToken());
}
