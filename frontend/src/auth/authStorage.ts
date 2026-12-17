import type { AuthResponse, AuthSession, Role } from "./types";

const SESSION_KEY = "hrm.auth.session";

/**
 * Access token lives here — in memory only.
 * Never written to localStorage, so XSS cannot steal it.
 */
let accessToken: string | null = null;
let sessionCache: AuthSession | null = readSession();

function readSession(): AuthSession | null {
  const raw = localStorage.getItem(SESSION_KEY);
  if (!raw) return null;
  try {
    const session = JSON.parse(raw) as AuthSession;
    return session.expiresAt > Date.now() ? session : null;
  } catch {
    localStorage.removeItem(SESSION_KEY);
    return null;
  }
}

export function saveAuthSession(response: AuthResponse): void {
  accessToken = response.token;

  const session: AuthSession = {
    username: response.username,
    role: response.role,
    mustChangePassword: response.mustChangePassword === true,
    expiresAt: Date.now() + response.expiresIn * 1000,
  };
  sessionCache = session;
  localStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

export function updateAccessToken(token: string, expiresIn: number): void {
  accessToken = token;
  if (sessionCache) {
    sessionCache = { ...sessionCache, expiresAt: Date.now() + expiresIn * 1000 };
    localStorage.setItem(SESSION_KEY, JSON.stringify(sessionCache));
  }
}

export function getAccessToken(): string | null {
  return accessToken;
}

export function getAuthSession(): AuthSession | null {
  if (sessionCache && sessionCache.expiresAt > Date.now()) return sessionCache;
  sessionCache = readSession();
  return sessionCache;
}

export function getUsername(): string | null {
  return getAuthSession()?.username ?? null;
}

export function getRole(): Role | null {
  return getAuthSession()?.role ?? null;
}

export function clearAuthSession(): void {
  accessToken = null;
  sessionCache = null;
  localStorage.removeItem(SESSION_KEY);
}

export function isAuthenticated(): boolean {
  return accessToken !== null && getAuthSession() !== null;
}
