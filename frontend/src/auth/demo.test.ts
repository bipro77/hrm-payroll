import { afterEach, describe, expect, it, vi } from "vitest";
import { isDemoMode, isDemoUser } from "./demo";

describe("demo mode", () => {
  afterEach(() => vi.unstubAllEnvs());

  it("is off unless the build switches it on", () => {
    vi.stubEnv("VITE_DEMO_MODE", "false");
    vi.stubEnv("VITE_DEMO_PASSWORD", "secret-demo");
    expect(isDemoMode()).toBe(false);
    expect(isDemoUser("demo.hr")).toBe(false);
  });

  it("stays off without a demo password", () => {
    vi.stubEnv("VITE_DEMO_MODE", "true");
    vi.stubEnv("VITE_DEMO_PASSWORD", "");
    expect(isDemoMode()).toBe(false);
  });

  it("recognises only the demo accounts", () => {
    vi.stubEnv("VITE_DEMO_MODE", "true");
    vi.stubEnv("VITE_DEMO_PASSWORD", "secret-demo");
    expect(isDemoUser("demo.hr")).toBe(true);
    expect(isDemoUser("demo.employee")).toBe(true);
    expect(isDemoUser("hr.manager")).toBe(false);
    expect(isDemoUser(null)).toBe(false);
  });
});
