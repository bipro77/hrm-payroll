import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { DraftReviewButton, PayslipWarnings } from "./PayrollReview";

const api = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock("../../api/axios", () => ({ default: api }));

const flagged = {
  data: {
    draftsChecked: 2,
    flagged: [{ payrollId: 4, employeeName: "Arif", warnings: [{ code: "ZERO_NET_PAY", message: "Net pay is zero." }] }],
  },
};

describe("payroll review", () => {
  beforeEach(() => { api.get.mockReset(); });

  it("lists the drafts worth checking", async () => {
    api.get.mockResolvedValue(flagged);
    render(<DraftReviewButton />);
    const user = userEvent.setup();

    await user.click(screen.getByRole("button", { name: "Check drafts" }));
    await user.click(await screen.findByRole("button", { name: "Check" }));

    expect(await screen.findByText("Net pay is zero.")).toBeInTheDocument();
    expect(screen.getByText(/Checked 2 drafts/)).toHaveTextContent("1 to look at.");
  });

  it("summarises with AI only when asked", async () => {
    api.get.mockImplementation(async (url: string) =>
      url === "/payroll/review/summary"
        ? { data: { summary: "Check Arif first." } }
        : { data: { ...flagged.data, aiAvailable: true } });
    render(<DraftReviewButton />);
    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Check drafts" }));
    await user.click(await screen.findByRole("button", { name: "Check" }));
    expect(api.get).toHaveBeenCalledTimes(1);

    await user.click(await screen.findByRole("button", { name: "Summarise with AI" }));

    expect(await screen.findByText("Check Arif first.")).toBeInTheDocument();
  });

  it("shows the warnings of the payslip being approved", async () => {
    api.get.mockResolvedValue(flagged);
    render(<PayslipWarnings payrollId={4} month={5} year={2026} />);

    expect(await screen.findByText("Net pay is zero.")).toBeInTheDocument();
    expect(api.get).toHaveBeenCalledWith("/payroll/review", { params: { month: 5, year: 2026 } });
  });

  it("says so when the check could not run", async () => {
    api.get.mockRejectedValue(new Error("down"));
    render(<PayslipWarnings payrollId={4} month={5} year={2026} />);

    expect(await screen.findByText("The automatic check could not run.")).toBeInTheDocument();
  });
});
