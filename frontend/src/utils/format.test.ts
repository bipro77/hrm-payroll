import { describe, expect, it } from "vitest";
import { formatDate, formatMoney, timeAgo } from "./format";

describe("formatMoney", () => {
  it("adds the dollar sign and separators", () => {
    expect(formatMoney(60000)).toBe("$60,000.00");
    expect(formatMoney(4262.5)).toBe("$4,262.50");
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

describe("timeAgo", () => {
  const now = new Date("2026-12-17T12:00:00Z").getTime();
  const ago = (ms: number) => new Date(now - ms).toISOString();

  it.each([
    [10_000, "just now"],
    [5 * 60_000, "5 min ago"],
    [3 * 3_600_000, "3 h ago"],
    [2 * 86_400_000, "2 d ago"],
  ])("%d ms ago reads %s", (ms, expected) => {
    expect(timeAgo(ago(ms), now)).toBe(expected);
  });

  it("falls back to the date after a week", () => {
    expect(timeAgo("2026-12-01T10:00:00Z", now)).toBe("01 Dec 2026");
  });

  it("does not show the future as negative time", () => {
    expect(timeAgo(new Date(now + 60_000).toISOString(), now)).toBe("just now");
  });

  it("gives a dash when there is no usable time", () => {
    expect(timeAgo(null)).toBe("—");
    expect(timeAgo("not a date")).toBe("—");
  });
});
