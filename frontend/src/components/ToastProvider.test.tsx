import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import ToastProvider from "./ToastProvider";
import { useToast } from "./toast-context";

function Buttons() {
  const toast = useToast();
  return (
    <>
      <button onClick={() => toast.success("Saved")}>save</button>
      <button onClick={() => toast.error("Failed")}>fail</button>
    </>
  );
}

describe("ToastProvider", () => {
  it("shows the messages that pages send", async () => {
    render(
      <ToastProvider>
        <Buttons />
      </ToastProvider>,
    );

    await userEvent.click(screen.getByText("save"));
    await userEvent.click(screen.getByText("fail"));

    expect(await screen.findByText("Saved")).toBeInTheDocument();
    expect(screen.getByText("Failed")).toBeInTheDocument();
  });

  it("refuses to work without a provider, so a missing one is noticed", () => {
    expect(() => render(<Buttons />)).toThrow(/ToastProvider/);
  });
});
