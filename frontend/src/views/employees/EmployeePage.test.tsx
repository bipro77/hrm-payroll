import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AxiosError, type AxiosResponse } from "axios";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../../auth/types";
import ToastProvider from "../../components/ToastProvider";
import EmployeePage from "./EmployeePage";

const api = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  delete: vi.fn(),
}));
const session = vi.hoisted(() => ({ role: "HR_MANAGER" as Role | null }));

vi.mock("../../api/axios", () => ({ default: api }));
vi.mock("../../auth/authStorage", () => ({ getRole: () => session.role }));

const alice = { id: 1, name: "Alice Rahman", email: "alice@example.com", department: "Finance", salary: 50000, hasAccount: false };
const bob = { id: 2, name: "Bob Khan", email: "bob@example.com", hasAccount: true, invitationPending: true };
const carol = { id: 3, name: "Carol Das", email: "carol@example.com", hasAccount: true, invitationPending: false };

function listOf(content: unknown[], totalElements = content.length) {
  api.get.mockResolvedValue({ data: { content, totalElements } });
}

function httpError(status: number, message: string): AxiosError {
  const response = { status, data: { message }, statusText: "", headers: {}, config: {} } as AxiosResponse;
  return new AxiosError("Request failed", String(status), undefined, undefined, response);
}

async function renderPage() {
  render(<ToastProvider><EmployeePage /></ToastProvider>);
  await screen.findByText("Alice Rahman");
}

async function openAddModal(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole("button", { name: "Add employee" }));
  return within(await openDialog());
}

// CoreUI fades modals in and moves focus when the fade ends. Typing before that loses keystrokes.
async function openDialog() {
  const dialog = await screen.findByRole("dialog");
  await waitFor(() => expect(dialog).toHaveClass("show"));
  return dialog;
}

describe("EmployeePage", () => {
  beforeEach(() => {
    Object.values(api).forEach((fn) => fn.mockReset());
    session.role = "HR_MANAGER";
    listOf([alice, bob, carol]);
    vi.spyOn(console, "error").mockImplementation(() => {});
  });

  afterEach(() => vi.restoreAllMocks());

  describe("list", () => {
    it("shows each employee with the right login badge", async () => {
      await renderPage();

      expect(screen.getByText("bob@example.com")).toBeInTheDocument();
      expect(screen.getByText("No account")).toBeInTheDocument();
      expect(screen.getByText("Invited")).toBeInTheDocument();
      expect(screen.getByText("Active")).toBeInTheDocument();
      expect(screen.getByText("Total Employees: 3")).toBeInTheDocument();
    });

    it("shows an error when the list cannot be loaded", async () => {
      api.get.mockRejectedValue(new Error("down"));
      render(<ToastProvider><EmployeePage /></ToastProvider>);

      expect(await screen.findByText("Failed to load employees")).toBeInTheDocument();
    });

    it("offers Create account only to employees without a login", async () => {
      await renderPage();

      expect(screen.getByLabelText("Create login account for Alice Rahman")).toBeInTheDocument();
      expect(screen.queryByLabelText("Create login account for Bob Khan")).not.toBeInTheDocument();
      expect(screen.queryByLabelText("Create login account for Carol Das")).not.toBeInTheDocument();
    });

    it("offers a resend button only while an invitation is pending", async () => {
      await renderPage();

      expect(screen.getByLabelText("Send invitation again to Bob Khan")).toBeInTheDocument();
      expect(screen.queryByLabelText("Send invitation again to Carol Das")).not.toBeInTheDocument();
      expect(screen.queryByLabelText("Send invitation again to Alice Rahman")).not.toBeInTheDocument();
    });

    it("disables Prev on the first page and Next on the last", async () => {
      await renderPage();
      expect(screen.getByRole("button", { name: "Prev" })).toBeDisabled();
      expect(screen.getByRole("button", { name: "Next" })).toBeDisabled();
    });

    it("asks for the next page when there are more employees", async () => {
      const user = userEvent.setup();
      listOf([alice, bob, carol], 12);
      await renderPage();

      await user.click(screen.getByRole("button", { name: "Next" }));

      await waitFor(() =>
        expect(api.get).toHaveBeenLastCalledWith("/employees", { params: { page: 1, size: 5, sortBy: "id" } }),
      );
      expect(await screen.findByText("Page: 2")).toBeInTheDocument();
    });
  });

  describe("add employee", () => {
    it("keeps the submit button disabled until a name and email are entered", async () => {
      const user = userEvent.setup();
      await renderPage();
      const modal = await openAddModal(user);
      const submit = modal.getByRole("button", { name: "Add employee" });

      expect(submit).toBeDisabled();
      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      expect(submit).toBeDisabled();
      await user.type(modal.getByLabelText("Email (also the login name)"), "dina@example.com");
      expect(submit).toBeEnabled();
    });

    it("creates the employee and an account, then reloads the list", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({ data: { accountCreated: true, invitationSent: true } });
      await renderPage();
      const modal = await openAddModal(user);

      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      await user.type(modal.getByLabelText("Email (also the login name)"), "dina@example.com");
      await user.click(modal.getByRole("button", { name: "Add employee" }));

      await waitFor(() =>
        expect(api.post).toHaveBeenCalledWith(
          "/employees/onboard",
          expect.objectContaining({
            name: "Dina Roy",
            email: "dina@example.com",
            createAccount: true,
            role: "EMPLOYEE",
          }),
        ),
      );
      expect(await screen.findByText(/An invitation email was sent/)).toBeInTheDocument();
      expect(api.get).toHaveBeenCalledTimes(2);
    });

    it("warns when the account was created but the email could not be sent", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({ data: { accountCreated: true, invitationSent: false } });
      await renderPage();
      const modal = await openAddModal(user);

      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      await user.type(modal.getByLabelText("Email (also the login name)"), "dina@example.com");
      await user.click(modal.getByRole("button", { name: "Add employee" }));

      expect(await screen.findByText(/invitation email could not be sent/)).toBeInTheDocument();
    });

    it("adds an employee without a login when the account box is unticked", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({ data: { accountCreated: false, invitationSent: false } });
      await renderPage();
      const modal = await openAddModal(user);

      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      await user.type(modal.getByLabelText("Email (also the login name)"), "dina@example.com");
      await user.click(modal.getByLabelText("Create a login account and email an invitation"));
      await user.click(modal.getByRole("button", { name: "Add employee" }));

      await waitFor(() =>
        expect(api.post).toHaveBeenCalledWith(
          "/employees/onboard",
          expect.objectContaining({ createAccount: false, role: undefined }),
        ),
      );
      expect(await screen.findByText("Employee added (no login account).")).toBeInTheDocument();
    });

    it("shows the server's message when the email is already used", async () => {
      const user = userEvent.setup();
      api.post.mockRejectedValue(httpError(409, "An employee with this email already exists"));
      await renderPage();
      const modal = await openAddModal(user);

      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      await user.type(modal.getByLabelText("Email (also the login name)"), "alice@example.com");
      await user.click(modal.getByRole("button", { name: "Add employee" }));

      expect(await screen.findByText("An employee with this email already exists")).toBeInTheDocument();
    });
  });

  describe("role choices follow the signed-in role", () => {
    async function roleOptions() {
      const user = userEvent.setup();
      await renderPage();
      const modal = await openAddModal(user);
      const select = modal.queryByLabelText("Role");
      return select ? within(select).getAllByRole("option").map((o) => o.textContent) : null;
    }

    it("lets a super admin choose admin, HR manager or employee", async () => {
      session.role = "SUPER_ADMIN";
      expect(await roleOptions()).toEqual(["EMPLOYEE", "HR_MANAGER", "ADMIN"]);
    });

    it("lets an admin choose HR manager or employee, never admin", async () => {
      session.role = "ADMIN";
      expect(await roleOptions()).toEqual(["EMPLOYEE", "HR_MANAGER"]);
    });

    it("gives an HR manager no choice, only the employee role", async () => {
      session.role = "HR_MANAGER";
      expect(await roleOptions()).toBeNull();
    });

    it("sends the role a super admin picked", async () => {
      const user = userEvent.setup();
      session.role = "SUPER_ADMIN";
      api.post.mockResolvedValue({ data: { accountCreated: true, invitationSent: true } });
      await renderPage();
      const modal = await openAddModal(user);

      await user.type(modal.getByLabelText("Name"), "Dina Roy");
      await user.type(modal.getByLabelText("Email (also the login name)"), "dina@example.com");
      await user.selectOptions(modal.getByLabelText("Role"), "HR_MANAGER");
      await user.click(modal.getByRole("button", { name: "Add employee" }));

      await waitFor(() =>
        expect(api.post).toHaveBeenCalledWith("/employees/onboard", expect.objectContaining({ role: "HR_MANAGER" })),
      );
    });
  });

  describe("create account for an existing employee", () => {
    it("creates the account and tells HR where the invitation went", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({ data: { invitationSent: true } });
      await renderPage();

      await user.click(screen.getByLabelText("Create login account for Alice Rahman"));
      const modal = within(await openDialog());
      expect(modal.getByText("alice@example.com")).toBeInTheDocument();
      await user.click(modal.getByRole("button", { name: "Create account and send invitation" }));

      await waitFor(() => expect(api.post).toHaveBeenCalledWith("/employees/1/account", { role: "EMPLOYEE" }));
      expect(await screen.findByText("Account created. An invitation email was sent to alice@example.com.")).toBeInTheDocument();
      expect(api.get).toHaveBeenCalledTimes(2);
    });

    it("warns when the invitation email failed", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({ data: { invitationSent: false } });
      await renderPage();

      await user.click(screen.getByLabelText("Create login account for Alice Rahman"));
      const modal = within(await openDialog());
      await user.click(modal.getByRole("button", { name: "Create account and send invitation" }));

      expect(await screen.findByText(/Account created, but the invitation email could not be sent/)).toBeInTheDocument();
    });

    it("shows the server's message when the account cannot be created", async () => {
      const user = userEvent.setup();
      api.post.mockRejectedValue(httpError(409, "This employee already has a login account"));
      await renderPage();

      await user.click(screen.getByLabelText("Create login account for Alice Rahman"));
      const modal = within(await openDialog());
      await user.click(modal.getByRole("button", { name: "Create account and send invitation" }));

      expect(await screen.findByText("This employee already has a login account")).toBeInTheDocument();
    });
  });

  describe("resend invitation", () => {
    it("sends the invitation again and confirms it", async () => {
      const user = userEvent.setup();
      api.post.mockResolvedValue({});
      await renderPage();

      await user.click(screen.getByLabelText("Send invitation again to Bob Khan"));

      await waitFor(() => expect(api.post).toHaveBeenCalledWith("/employees/2/invitation"));
      expect(await screen.findByText("Invitation sent to bob@example.com")).toBeInTheDocument();
    });

    it("shows the error when sending fails", async () => {
      const user = userEvent.setup();
      api.post.mockRejectedValue(httpError(400, "This employee has already chosen a password."));
      await renderPage();

      await user.click(screen.getByLabelText("Send invitation again to Bob Khan"));

      expect(await screen.findByText("This employee has already chosen a password.")).toBeInTheDocument();
    });
  });

  describe("delete", () => {
    it("does nothing when HR cancels the confirmation", async () => {
      const user = userEvent.setup();
      vi.spyOn(window, "confirm").mockReturnValue(false);
      await renderPage();

      await user.click(screen.getByLabelText("Delete Alice Rahman"));

      expect(window.confirm).toHaveBeenCalledWith("Delete Alice Rahman?");
      expect(api.delete).not.toHaveBeenCalled();
    });

    it("deletes the employee after confirmation and reloads the list", async () => {
      const user = userEvent.setup();
      vi.spyOn(window, "confirm").mockReturnValue(true);
      api.delete.mockResolvedValue({});
      await renderPage();

      await user.click(screen.getByLabelText("Delete Alice Rahman"));

      await waitFor(() => expect(api.delete).toHaveBeenCalledWith("/employees/1"));
      expect(await screen.findByText("Employee deleted successfully")).toBeInTheDocument();
      expect(api.get).toHaveBeenCalledTimes(2);
    });

    it("shows the server's message when the delete is refused", async () => {
      const user = userEvent.setup();
      vi.spyOn(window, "confirm").mockReturnValue(true);
      api.delete.mockRejectedValue(httpError(409, "Employee has payroll records"));
      await renderPage();

      await user.click(screen.getByLabelText("Delete Alice Rahman"));

      expect(await screen.findByText("Employee has payroll records")).toBeInTheDocument();
    });
  });

  describe("edit", () => {
    it("fills the form from the employee and saves the changes", async () => {
      const user = userEvent.setup();
      api.put.mockResolvedValue({ data: { ...alice, department: "Accounts" } });
      await renderPage();

      await user.click(screen.getByLabelText("Edit Alice Rahman"));
      const modal = within(await openDialog());
      expect(modal.getByLabelText("Name")).toHaveValue("Alice Rahman");

      const department = modal.getByLabelText("Department");
      await user.clear(department);
      await user.type(department, "Accounts");
      await user.click(modal.getByRole("button", { name: "Save changes" }));

      await waitFor(() =>
        expect(api.put).toHaveBeenCalledWith(
          "/employees/1",
          expect.objectContaining({ department: "Accounts", joiningDate: undefined }),
        ),
      );
      expect(await screen.findByText("Employee updated successfully")).toBeInTheDocument();
      expect(await screen.findByText("Accounts")).toBeInTheDocument();
    });
  });
});
