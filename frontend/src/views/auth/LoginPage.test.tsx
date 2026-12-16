import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AxiosError, type AxiosResponse } from "axios";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import LoginPage from "./LoginPage";

const auth = vi.hoisted(() => ({ login: vi.fn() }));
vi.mock("../../auth/authService", () => auth);

function renderLogin(state?: unknown) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: "/login", state }]}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/dashboard" element={<div>Dashboard page</div>} />
        <Route path="/leaves" element={<div>Leaves page</div>} />
        <Route path="/forgot-password" element={<div>Forgot password page</div>} />
      </Routes>
    </MemoryRouter>,
  );
}

async function fillAndSubmit(username: string, password: string) {
  const user = userEvent.setup();
  if (username) await user.type(screen.getByPlaceholderText("Username or email"), username);
  if (password) await user.type(screen.getByPlaceholderText("Password"), password);
  await user.click(screen.getByRole("button", { name: "Sign in" }));
}

function httpError(status: number, message?: string): AxiosError {
  const response = { status, data: message ? { message } : {}, statusText: "", headers: {}, config: {} } as AxiosResponse;
  return new AxiosError("Request failed", String(status), undefined, undefined, response);
}

describe("LoginPage", () => {
  beforeEach(() => { auth.login.mockClear(); });

  it("does not call the server when the form is empty and shows what is missing", async () => {
    renderLogin();
    await fillAndSubmit("", "");

    expect(auth.login).not.toHaveBeenCalled();
    expect(await screen.findByText("Username or email is required.")).toBeInTheDocument();
    expect(screen.getByText("Password is required.")).toBeInTheDocument();
  });

  it("rejects a malformed email address", async () => {
    renderLogin();
    await fillAndSubmit("not-an@email", "secret123");

    expect(auth.login).not.toHaveBeenCalled();
    expect(await screen.findByText("Enter a valid email address.")).toBeInTheDocument();
  });

  it("rejects a password that is too short", async () => {
    renderLogin();
    await fillAndSubmit("hr.manager", "ab");

    expect(auth.login).not.toHaveBeenCalled();
    expect(await screen.findByText("Password is too short.")).toBeInTheDocument();
  });

  it("signs in with trimmed credentials and opens the dashboard", async () => {
    auth.login.mockResolvedValue({});
    renderLogin();
    await fillAndSubmit("  hr.manager  ", "secret123");

    await waitFor(() =>
      expect(auth.login).toHaveBeenCalledWith({ username: "hr.manager", password: "secret123" }),
    );
    expect(await screen.findByText("Dashboard page")).toBeInTheDocument();
  });

  it("returns the user to the page they were trying to open", async () => {
    auth.login.mockResolvedValue({});
    renderLogin({ from: { pathname: "/leaves" } });
    await fillAndSubmit("hr.manager", "secret123");

    expect(await screen.findByText("Leaves page")).toBeInTheDocument();
  });

  it("shows the server's message when the password is wrong", async () => {
    auth.login.mockImplementation(async () => {
      throw httpError(401, "Invalid username or password");
    });
    renderLogin();
    await fillAndSubmit("hr.manager", "wrong-pass");

    expect(await screen.findByRole("alert")).toHaveTextContent("Invalid username or password");
    expect(screen.queryByText("Dashboard page")).not.toBeInTheDocument();
  });

  it("counts down and blocks sign-in while locked out", async () => {
    auth.login.mockImplementation(async () => {
      const err = httpError(429, "Too many login attempts");
      err.response!.headers = { "retry-after": "62" };
      throw err;
    });
    renderLogin();
    await fillAndSubmit("hr.manager", "wrong-pass");

    expect(await screen.findByRole("timer")).toHaveTextContent("Try again in 1:02");
    expect(screen.getByRole("button", { name: "Sign in" })).toBeDisabled();
    await waitFor(() => expect(screen.getByRole("timer")).toHaveTextContent("1:01"), { timeout: 2500 });
  });

  it("allows signing in again when the wait is over", async () => {
    auth.login.mockImplementation(async () => {
      const err = httpError(429, "Too many login attempts");
      err.response!.headers = { "retry-after": "1" };
      throw err;
    });
    renderLogin();
    await fillAndSubmit("hr.manager", "wrong-pass");
    await screen.findByRole("timer");

    await waitFor(() => expect(screen.queryByRole("timer")).not.toBeInTheDocument(), { timeout: 2500 });
    expect(screen.getByRole("button", { name: "Sign in" })).toBeEnabled();
  });

  it("says the server is unreachable when there is no response", async () => {
    auth.login.mockImplementation(async () => {
      throw new AxiosError("Network Error", "ERR_NETWORK");
    });
    renderLogin();
    await fillAndSubmit("hr.manager", "secret123");

    expect(await screen.findByRole("alert")).toHaveTextContent("Cannot reach the server");
  });

  it("says the server took too long on a timeout", async () => {
    auth.login.mockImplementation(async () => {
      throw new AxiosError("timeout", "ECONNABORTED");
    });
    renderLogin();
    await fillAndSubmit("hr.manager", "secret123");

    expect(await screen.findByRole("alert")).toHaveTextContent("The server took too long to respond.");
  });

  it("shows a message passed from another page, such as after a password reset", () => {
    renderLogin({ message: "Password updated. Please sign in." });
    expect(screen.getByRole("alert")).toHaveTextContent("Password updated. Please sign in.");
  });

  it("shows and hides the password", async () => {
    renderLogin();
    const user = userEvent.setup();
    const field = screen.getByPlaceholderText("Password");
    expect(field).toHaveAttribute("type", "password");

    await user.click(screen.getByTitle("Show password"));
    expect(field).toHaveAttribute("type", "text");

    await user.click(screen.getByTitle("Hide password"));
    expect(field).toHaveAttribute("type", "password");
  });

  it("links to the forgot password page", async () => {
    renderLogin();
    await userEvent.setup().click(screen.getByText("Forgot password?"));
    expect(await screen.findByText("Forgot password page")).toBeInTheDocument();
  });

  it("offers no demo buttons in a normal build", () => {
    vi.stubEnv("VITE_DEMO_MODE", "false");
    renderLogin();
    expect(screen.queryByRole("button", { name: "Try as HR" })).not.toBeInTheDocument();
    expect(screen.queryByText(/Do not enter a real password/)).not.toBeInTheDocument();
    vi.unstubAllEnvs();
  });

  it("warns demo visitors not to type a real password", () => {
    vi.stubEnv("VITE_DEMO_MODE", "true");
    vi.stubEnv("VITE_DEMO_PASSWORD", "secret-demo");
    renderLogin();
    expect(screen.getByText(/Do not enter a real password/)).toBeInTheDocument();
    vi.unstubAllEnvs();
  });

  it.each([
    ["Try as HR", "demo.hr"],
    ["Try as Employee", "demo.employee"],
  ])("signs in with one click: %s", async (button, username) => {
    vi.stubEnv("VITE_DEMO_MODE", "true");
    vi.stubEnv("VITE_DEMO_PASSWORD", "secret-demo");
    auth.login.mockResolvedValue({});
    renderLogin();

    await userEvent.setup().click(screen.getByRole("button", { name: button }));

    expect(auth.login).toHaveBeenCalledWith({ username, password: "secret-demo" });
    expect(await screen.findByText("Dashboard page")).toBeInTheDocument();
    vi.unstubAllEnvs();
  });
});
