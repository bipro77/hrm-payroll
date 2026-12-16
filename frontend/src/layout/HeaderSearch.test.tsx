import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../api/axios";
import HeaderSearch from "./HeaderSearch";

describe("HeaderSearch", () => {
  afterEach(() => vi.restoreAllMocks());

  const open = (available = true) => {
    const get = vi.spyOn(API, "get").mockResolvedValue({ data: { available, examples: ["Find Nadia"] } });
    const view = render(<MemoryRouter><HeaderSearch /></MemoryRouter>);
    return { get, ...view };
  };

  it("is absent when the server has no AI", async () => {
    const { get, container } = open(false);

    await waitFor(() => expect(get).toHaveBeenCalledWith("/chat"));
    expect(container).toBeEmptyDOMElement();
  });

  it("opens with Ctrl+K, answers in place and closes with Escape", async () => {
    const post = vi.spyOn(API, "post").mockResolvedValue({
      data: { answer: "1 employee found:", items: ["Nadia Karim"], link: "/employees" },
    });
    open();
    const box = await screen.findByRole("searchbox", { name: "Ask PayCore" });

    await userEvent.keyboard("{Control>}k{/Control}");
    expect(box).toHaveFocus();
    await userEvent.click(screen.getByRole("button", { name: "Find Nadia" }));

    expect(post).toHaveBeenCalledWith("/chat", { question: "Find Nadia" });
    expect(await screen.findByText("Nadia Karim")).toBeInTheDocument();

    await userEvent.keyboard("{Escape}");
    expect(screen.queryByText("Nadia Karim")).not.toBeInTheDocument();
  });

  it("shows a failure and closes on a click outside", async () => {
    vi.spyOn(API, "post").mockRejectedValue(new Error("down"));
    open();

    await userEvent.type(await screen.findByRole("searchbox"), "my leave?{Enter}");
    expect(await screen.findByRole("alert")).toHaveTextContent("Could not answer that");

    await userEvent.click(document.body);
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});
