import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import API from "../../api/axios";
import ToastProvider from "../../components/ToastProvider";
import ProfilePage from "./ProfilePage";

const account = { username: "arif", email: "arif@example.test", role: "EMPLOYEE" };
const contact = { phone: null, address: "Dhaka", emergencyContactName: null, emergencyContactPhone: null };
const employee = {
  name: "Arif Hossain", department: "IT", designation: null, joiningDate: "2024-03-01", salary: 5000, contact,
};

describe("ProfilePage", () => {
  afterEach(() => vi.restoreAllMocks());

  const open = (data: object) => {
    vi.spyOn(API, "get").mockResolvedValue({ data });
    render(<MemoryRouter><ToastProvider><ProfilePage /></ToastProvider></MemoryRouter>);
  };

  it("shows employment as text and saves only the contact details", async () => {
    const put = vi.spyOn(API, "put").mockResolvedValue({
      data: { ...account, employee: { ...employee, contact: { ...contact, phone: "01700000000" } } },
    });
    open({ ...account, employee });

    await userEvent.type(await screen.findByLabelText("Phone"), "01700000000");
    await userEvent.click(screen.getByRole("button", { name: "Save" }));

    expect(put).toHaveBeenCalledWith("/profile/contact", {
      phone: "01700000000", address: "Dhaka", emergencyContactName: "", emergencyContactPhone: "",
    });
    expect(await screen.findByText("Contact details saved")).toBeInTheDocument();
    expect(screen.getByText("$5,000.00")).toBeInTheDocument();
    expect(screen.queryByLabelText("Basic salary")).not.toBeInTheDocument();
  });

  it("shows why saving failed", async () => {
    vi.spyOn(API, "put").mockRejectedValue(new Error("down"));
    open({ ...account, employee });

    await userEvent.click(await screen.findByRole("button", { name: "Save" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Could not save");
  });

  it("shows only the account when there is no employee record", async () => {
    open({ ...account, employee: null });

    expect(await screen.findByText(/not linked to an employee profile/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Save" })).not.toBeInTheDocument();
  });
});
