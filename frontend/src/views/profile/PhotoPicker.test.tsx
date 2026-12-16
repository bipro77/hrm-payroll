import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import ToastProvider from "../../components/ToastProvider";
import PhotoPicker from "./PhotoPicker";

describe("PhotoPicker", () => {
  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => "blob:mine");
    URL.revokeObjectURL = vi.fn();
  });
  afterEach(() => vi.restoreAllMocks());

  const open = (picture: Blob | string) => {
    vi.spyOn(API, "get").mockResolvedValue({ data: picture });
    return render(<ToastProvider><PhotoPicker name="Nadia Karim" /></ToastProvider>);
  };

  it("shows initials and no remove button without a picture", async () => {
    open("");

    expect(await screen.findByText("NK")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Add picture" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Remove" })).not.toBeInTheDocument();
  });

  it("uploads the chosen file", async () => {
    const put = vi.spyOn(API, "put").mockResolvedValue({});
    open("");

    await userEvent.upload(screen.getByLabelText("Choose a picture"),
      new File(["x"], "me.png", { type: "image/png" }));

    await waitFor(() => expect(put).toHaveBeenCalledWith("/profile/photo", expect.any(FormData)));
    expect(await screen.findByText("Picture saved")).toBeInTheDocument();
  });

  it("refuses another kind of file without sending it", async () => {
    const put = vi.spyOn(API, "put");
    open("");

    fireEvent.change(screen.getByLabelText("Choose a picture"),
      { target: { files: [new File(["x"], "a.gif", { type: "image/gif" })] } });

    expect(await screen.findByRole("alert")).toHaveTextContent("JPEG or PNG");
    expect(put).not.toHaveBeenCalled();
  });

  it("removes the picture that is there", async () => {
    const remove = vi.spyOn(API, "delete").mockResolvedValue({});
    open(new Blob(["jpeg"]));

    await userEvent.click(await screen.findByRole("button", { name: "Remove" }));

    expect(remove).toHaveBeenCalledWith("/profile/photo");
  });
});
