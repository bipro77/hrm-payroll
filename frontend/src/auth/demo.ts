/**
 * Public demo build. Switched on at build time with VITE_DEMO_MODE=true.
 *
 * The demo password ends up in the bundle on purpose: the demo accounts are read-only
 * (the backend enforces that), so knowing it only lets a visitor look around.
 */
export const DEMO_ACCOUNTS = [
  { username: "demo.hr", label: "Try as HR" },
  { username: "demo.employee", label: "Try as Employee" },
] as const;

export function demoPassword(): string {
  return import.meta.env.VITE_DEMO_PASSWORD ?? "";
}

export function isDemoMode(): boolean {
  return import.meta.env.VITE_DEMO_MODE === "true" && demoPassword() !== "";
}

export function isDemoUser(username: string | null): boolean {
  return isDemoMode() && DEMO_ACCOUNTS.some((account) => account.username === username);
}
