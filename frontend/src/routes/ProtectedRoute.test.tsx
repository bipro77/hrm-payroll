import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../auth/types";
import ProtectedRoute from "./ProtectedRoute";

const storage = vi.hoisted(() => ({
  isAuthenticated: vi.fn<() => boolean>(),
  getRole: vi.fn<() => Role | null>(),
  getAuthSession: vi.fn<() => { mustChangePassword?: boolean } | null>(),
}));

vi.mock("../auth/authStorage", () => storage);

function renderRoute(roles?: Role[]) {
  return render(
    <MemoryRouter initialEntries={["/employees"]}>
      <Routes>
        <Route path="/login" element={<div>Login page</div>} />
        <Route path="/dashboard" element={<div>Dashboard page</div>} />
        <Route path="/change-password" element={<div>Change password page</div>} />
        <Route
          path="/employees"
          element={
            <ProtectedRoute roles={roles}>
              <div>Employees page</div>
            </ProtectedRoute>
          }
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("ProtectedRoute", () => {
  beforeEach(() => {
    storage.isAuthenticated.mockReset();
    storage.getRole.mockReset();
    storage.getAuthSession.mockReset();
    storage.getAuthSession.mockReturnValue({ mustChangePassword: false });
  });

  it("sends a signed-out visitor to the login page", () => {
    storage.isAuthenticated.mockReturnValue(false);
    renderRoute();
    expect(screen.getByText("Login page")).toBeInTheDocument();
    expect(screen.queryByText("Employees page")).not.toBeInTheDocument();
  });

  it("shows the page to a signed-in user when no roles are required", () => {
    storage.isAuthenticated.mockReturnValue(true);
    renderRoute();
    expect(screen.getByText("Employees page")).toBeInTheDocument();
  });

  it("shows the page when the user has an allowed role", () => {
    storage.isAuthenticated.mockReturnValue(true);
    storage.getRole.mockReturnValue("HR_MANAGER");
    renderRoute(["HR_MANAGER", "ADMIN"]);
    expect(screen.getByText("Employees page")).toBeInTheDocument();
  });

  it("sends a user without an allowed role to the dashboard", () => {
    storage.isAuthenticated.mockReturnValue(true);
    storage.getRole.mockReturnValue("EMPLOYEE");
    renderRoute(["HR_MANAGER", "ADMIN"]);
    expect(screen.getByText("Dashboard page")).toBeInTheDocument();
    expect(screen.queryByText("Employees page")).not.toBeInTheDocument();
  });

  it("sends a user who still has a temporary password to change it first", () => {
    storage.isAuthenticated.mockReturnValue(true);
    storage.getAuthSession.mockReturnValue({ mustChangePassword: true });
    renderRoute();
    expect(screen.getByText("Change password page")).toBeInTheDocument();
    expect(screen.queryByText("Employees page")).not.toBeInTheDocument();
  });

  it("sends a user with an unknown role to the dashboard", () => {
    storage.isAuthenticated.mockReturnValue(true);
    storage.getRole.mockReturnValue(null);
    renderRoute(["ADMIN"]);
    expect(screen.getByText("Dashboard page")).toBeInTheDocument();
  });
});
