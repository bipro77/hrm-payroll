import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import LandingPage from "./LandingPage";

const auth = vi.hoisted(() => ({ isAuthenticated: vi.fn<() => boolean>() }));
const demo = vi.hoisted(() => ({ isDemoMode: vi.fn<() => boolean>() }));

vi.mock("../../auth/authStorage", () => auth);
vi.mock("../../auth/authService", () => ({ login: vi.fn() }));
vi.mock("../../auth/demo", () => ({
  DEMO_ACCOUNTS: [
    { username: "demo.hr", label: "Try as HR" },
    { username: "demo.employee", label: "Try as Employee" },
  ],
  demoPassword: () => "x",
  isDemoMode: demo.isDemoMode,
}));

function renderLanding() {
  render(
    <MemoryRouter initialEntries={["/"]}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<div>Dashboard page</div>} />
      </Routes>
    </MemoryRouter>,
  );
}

describe("LandingPage", () => {
  beforeEach(() => {
    auth.isAuthenticated.mockReset();
    demo.isDemoMode.mockReset();
  });

  it("introduces the product to a visitor and offers the demo accounts", () => {
    auth.isAuthenticated.mockReturnValue(false);
    demo.isDemoMode.mockReturnValue(true);

    renderLanding();

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("People, attendance and pay in one place.");
    expect(screen.getAllByRole("button", { name: "Try as HR" }).length).toBeGreaterThan(0);
    expect(screen.getAllByRole("button", { name: "Try as Employee" }).length).toBeGreaterThan(0);
    expect(screen.getByText(/Please do not enter a real password/)).toBeInTheDocument();
  });

  it("offers the normal sign-in when the build is not a demo", () => {
    auth.isAuthenticated.mockReturnValue(false);
    demo.isDemoMode.mockReturnValue(false);

    renderLanding();

    expect(screen.queryByRole("button", { name: "Try as HR" })).not.toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "Sign in" }).length).toBeGreaterThan(0);
    expect(screen.queryByText(/Please do not enter a real password/)).not.toBeInTheDocument();
  });

  it("sends a signed-in user straight to the dashboard", () => {
    auth.isAuthenticated.mockReturnValue(true);
    demo.isDemoMode.mockReturnValue(true);

    renderLanding();

    expect(screen.getByText("Dashboard page")).toBeInTheDocument();
  });
});
