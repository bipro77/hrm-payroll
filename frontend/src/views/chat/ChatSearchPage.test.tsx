import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import ChatSearchPage from "./ChatSearchPage";

describe("ChatSearchPage", () => {
  afterEach(() => vi.restoreAllMocks());

  const open = (available = true) => {
    vi.spyOn(API, "get").mockResolvedValue({ data: { available, examples: ["Find Nadia"] } });
    render(<MemoryRouter><ChatSearchPage /></MemoryRouter>);
  };

  it("says so when the server has no AI", async () => {
    open(false);

    expect(await screen.findByText(/AI is switched off/)).toBeInTheDocument();
    expect(screen.queryByLabelText("Your question")).not.toBeInTheDocument();
  });

  it("shows the answer to a typed question with a link to check it", async () => {
    const post = vi.spyOn(API, "post").mockResolvedValue({
      data: { answer: "Your leave balance:", items: ["Sick Leave: 9 of 12 days left"], link: "/my-leaves" },
    });
    open();

    await userEvent.type(await screen.findByLabelText("Your question"), "  my leave?  {Enter}");

    expect(post).toHaveBeenCalledWith("/chat", { question: "my leave?" });
    expect(await screen.findByText("Sick Leave: 9 of 12 days left")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Open page" })).toHaveAttribute("href", "/my-leaves");
    expect(screen.getByLabelText("Your question")).toHaveValue("");
  });

  it("asks an example on click and shows a failure", async () => {
    const post = vi.spyOn(API, "post").mockRejectedValue(new Error("down"));
    open();

    await userEvent.click(await screen.findByRole("button", { name: "Find Nadia" }));

    expect(post).toHaveBeenCalledWith("/chat", { question: "Find Nadia" });
    expect(await screen.findByRole("alert")).toHaveTextContent("Could not answer that");
  });
});
