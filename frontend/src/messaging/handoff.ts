/**
 * Carries the sign-in password from the login form to secure messaging, so the user's keys can be
 * opened without asking for the password a second time.
 *
 * It lives only in this variable: never in storage, never sent anywhere, and dropped as soon as
 * messaging has used it, when the user signs out, or after a few minutes.
 */
const KEEP_FOR_MS = 5 * 60_000;

let password: string | null = null;
let timer: ReturnType<typeof setTimeout> | undefined;

export function rememberPassword(value: string): void {
  clearTimeout(timer);
  password = value;
  timer = setTimeout(forgetPassword, KEEP_FOR_MS);
}

/** Reads without clearing, so a repeated effect run (React strict mode) still finds it. */
export function peekPassword(): string | null {
  return password;
}

export function forgetPassword(): void {
  clearTimeout(timer);
  password = null;
}
