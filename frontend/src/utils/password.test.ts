import { describe, expect, it } from "vitest";
import { isAcceptablePassword } from "./password";

describe("isAcceptablePassword", () => {
  it("accepts a password with every kind of character", () => {
    expect(isAcceptablePassword("Temp#Pass1")).toBe(true);
  });

  it("rejects one that is short, plain, or too long", () => {
    expect(isAcceptablePassword("Ab#1")).toBe(false);
    expect(isAcceptablePassword("password")).toBe(false);
    expect(isAcceptablePassword("Password1")).toBe(false);
    expect(isAcceptablePassword("Aa#1" + "x".repeat(70))).toBe(false);
  });
});
