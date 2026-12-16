import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import LeaveDraftBox from "./LeaveDraftBox";

describe("LeaveDraftBox", () => {
  afterEach(() => vi.restoreAllMocks());

  const describeLeave = async () => {
    await userEvent.type(await screen.findByLabelText("Describe your leave (optional)"), "  day off  ");
    await userEvent.click(screen.getByRole("button", { name: "Fill the form" }));
  };

  it("stays hidden when the server has no AI", async () => {
    const get = vi.spyOn(API, "get").mockResolvedValue({ data: { available: false } });

    const { container } = render(<LeaveDraftBox onDraft={vi.fn()} />);

    await waitFor(() => expect(get).toHaveBeenCalledWith("/leaves/draft"));
    expect(container).toBeEmptyDOMElement();
  });

  it("hands the draft to the form", async () => {
    vi.spyOn(API, "get").mockResolvedValue({ data: { available: true } });
    const draft = { leaveType: "CASUAL", startDate: "2030-01-06", endDate: "2030-01-07", reason: "day off" };
    const post = vi.spyOn(API, "post").mockResolvedValue({ data: draft });
    const onDraft = vi.fn();

    render(<LeaveDraftBox onDraft={onDraft} />);
    await describeLeave();

    await waitFor(() => expect(onDraft).toHaveBeenCalledWith(draft));
    expect(post).toHaveBeenCalledWith("/leaves/draft", { text: "day off" });
  });

  it("says so when the sentence cannot be read", async () => {
    vi.spyOn(API, "get").mockResolvedValue({ data: { available: true } });
    vi.spyOn(API, "post").mockRejectedValue(new Error("400"));
    const onDraft = vi.fn();

    render(<LeaveDraftBox onDraft={onDraft} />);
    await describeLeave();

    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(onDraft).not.toHaveBeenCalled();
  });
});
