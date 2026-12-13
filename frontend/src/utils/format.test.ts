import { describe, expect, it } from "vitest";
import { formatDate, formatMoney } from "./format";

describe("formatMoney", () => {
  it("adds the dollar sign and separators", () => {
    expect(formatMoney(60000, true)).toBe("$60,000");
    expect(formatMoney(4262.5, true)).toBe("$4,262.50");
    expect(formatMoney(85250)).toBe("$85,250.00");
    expect(formatMoney(undefined)).toBe("—");
  });
});

describe("formatDate", () => {
  it("keeps the calendar day of a plain date", () => {
    expect(formatDate("2026-11-20")).toBe("20 Nov 2026");
    expect(formatDate("2026-01-05")).toBe("05 Jan 2026");
  });

  it("shows a dash for nothing or nonsense", () => {
    expect(formatDate(null)).toBe("—");
    expect(formatDate("soon")).toBe("—");
  });
});
