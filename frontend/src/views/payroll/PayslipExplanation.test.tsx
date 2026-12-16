import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import PayslipExplanation from "./PayslipExplanation";

describe("PayslipExplanation", () => {
  afterEach(() => vi.restoreAllMocks());

  const ask = () => userEvent.click(screen.getByRole("button", { name: "Explain this payslip" }));

  it("asks only when clicked and labels AI text", async () => {
    const get = vi.spyOn(API, "get").mockResolvedValue({ data: { explanation: "You take home $10.", source: "AI" } });

    render(<PayslipExplanation payslipId={7} />);
    expect(get).not.toHaveBeenCalled();
    await ask();

    expect(await screen.findByText("You take home $10.")).toBeInTheDocument();
    expect(screen.getByText(/Written by AI/)).toBeInTheDocument();
    expect(get).toHaveBeenCalledWith("/payroll/7/explanation");
  });

  it("does not call the application's own text AI", async () => {
    vi.spyOn(API, "get").mockResolvedValue({ data: { explanation: "Net pay is $10.", source: "SUMMARY" } });

    render(<PayslipExplanation payslipId={7} />);
    await ask();

    expect(await screen.findByText("Standard summary of this payslip.")).toBeInTheDocument();
    expect(screen.queryByText(/Written by AI/)).not.toBeInTheDocument();
  });

  it("says so when the request fails", async () => {
    vi.spyOn(API, "get").mockRejectedValue(new Error("500"));

    render(<PayslipExplanation payslipId={7} />);
    await ask();

    expect(await screen.findByRole("alert")).toHaveTextContent("Could not explain this payslip");
  });
});
