import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import ToastProvider from "../../components/ToastProvider";
import AttendancePage from "./AttendancePage";

const api = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() }));

vi.mock("../../api/axios", () => ({ default: api }));
vi.mock("../../auth/authStorage", () => ({ getRole: () => "HR_MANAGER" }));

describe("AttendancePage", () => {
  beforeEach(() => {
    Object.values(api).forEach((fn) => fn.mockReset());
    // Every list and summary endpoint answers with an empty page.
    api.get.mockResolvedValue({ data: { content: [], totalElements: 0 } });
    vi.spyOn(console, "error").mockImplementation(() => {});
  });

  afterEach(() => vi.restoreAllMocks());

  it("lets HR switch to the Manage Attendance tab", async () => {
    const user = userEvent.setup();
    render(<ToastProvider><AttendancePage /></ToastProvider>);

    const manage = screen.getByRole("tab", { name: "Manage Attendance" });
    expect(screen.getByRole("tab", { name: "My Attendance" })).toHaveAttribute("aria-selected", "true");

    await user.click(manage);

    expect(manage).toHaveAttribute("aria-selected", "true");
    expect(await screen.findByText("All Employee Attendance")).toBeVisible();
  });
});
