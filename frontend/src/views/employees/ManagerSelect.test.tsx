import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import ManagerSelect from "./ManagerSelect";

const api = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock("../../api/axios", () => ({ default: api }));

const people = [
  { id: 1, name: "Nadia Karim", designation: "HR Manager", department: "HR", managerId: null },
  { id: 2, name: "Arif Hossain", designation: null, department: "IT", managerId: 1 },
];

describe("ManagerSelect", () => {
  beforeEach(() => {
    api.get.mockReset();
  });

  it("lists everyone, with their title when they have one, after the option for nobody", async () => {
    api.get.mockResolvedValue({ data: people });
    render(<ManagerSelect id="m" value={null} onChange={() => {}} />);

    expect(await screen.findByRole("option", { name: "Nadia Karim, HR Manager" })).toBeInTheDocument();
    expect(screen.getByRole("option", { name: "Arif Hossain" })).toBeInTheDocument();
    expect(screen.getByRole("option", { name: "Nobody (top of the chart)" })).toBeInTheDocument();
  });

  it("reports the choice as a number, and nobody as null", async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    api.get.mockResolvedValue({ data: people });
    render(<ManagerSelect id="m" value={null} onChange={onChange} />);
    await screen.findByRole("option", { name: "Arif Hossain" });

    await user.selectOptions(screen.getByLabelText("Reports to"), "2");
    expect(onChange).toHaveBeenLastCalledWith(2);

    await user.selectOptions(screen.getByLabelText("Reports to"), "");
    expect(onChange).toHaveBeenLastCalledWith(null);
  });

  it("leaves out the person being edited", async () => {
    api.get.mockResolvedValue({ data: people });
    render(<ManagerSelect id="m" value={1} excludeId={2} onChange={() => {}} />);

    await screen.findByRole("option", { name: /Nadia Karim/ });
    expect(screen.queryByRole("option", { name: "Arif Hossain" })).not.toBeInTheDocument();
  });

  it("still works for nobody when the list cannot be loaded", async () => {
    api.get.mockRejectedValue(new Error("down"));
    render(<ManagerSelect id="m" value={null} onChange={() => {}} />);

    await waitFor(() => expect(api.get).toHaveBeenCalled());
    expect(screen.getByRole("option", { name: "Nobody (top of the chart)" })).toBeInTheDocument();
  });
});
