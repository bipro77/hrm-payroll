import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import PayslipDownloadButton from "./PayslipDownloadButton";

describe("PayslipDownloadButton", () => {
  afterEach(() => vi.restoreAllMocks());

  it("fetches the PDF through the API and saves it", async () => {
    const get = vi.spyOn(API, "get").mockResolvedValue({ data: new Blob(["%PDF"]) });
    URL.createObjectURL = vi.fn(() => "blob:payslip");
    URL.revokeObjectURL = vi.fn();
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});

    render(<PayslipDownloadButton payslipId={7} month={3} year={2026} />);
    await userEvent.click(screen.getByRole("button", { name: "Download PDF" }));

    await waitFor(() => expect(click).toHaveBeenCalledOnce());
    expect(get).toHaveBeenCalledWith("/payroll/7/pdf", { responseType: "blob" });
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:payslip");
  });

  it("says so when the download fails", async () => {
    vi.spyOn(API, "get").mockRejectedValue(new Error("409"));

    render(<PayslipDownloadButton payslipId={7} month={3} year={2026} />);
    await userEvent.click(screen.getByRole("button", { name: "Download PDF" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Could not download the PDF");
  });
});
