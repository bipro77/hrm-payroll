import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import AppHeader from "./AppHeader";
import type { AuthSession, Role } from "../auth/types";

const storage = vi.hoisted(() => ({ getAuthSession: vi.fn<() => AuthSession | null>() }));
vi.mock("../auth/authStorage", () => storage);
vi.mock("../auth/authService", () => ({ logout: vi.fn() }));
// The search has its own tests and would call the server here.
vi.mock("./HeaderSearch", () => ({ default: () => null }));
// The picture loads from the server; its parts are tested on their own.
vi.mock("./HeaderAvatar", () => ({ default: () => null }));

function renderAs(role: Role) {
  storage.getAuthSession.mockReturnValue({ username: "someone", role, expiresAt: 0 });
  render(
    <MemoryRouter>
      <AppHeader onSidebarToggle={() => {}} />
    </MemoryRouter>,
  );
}

describe("AppHeader", () => {
  beforeEach(() => storage.getAuthSession.mockClear());

  it("hides the Employees link from an employee", () => {
    renderAs("EMPLOYEE");

    expect(screen.queryByRole("link", { name: "Employees" })).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Dashboard" })).toBeInTheDocument();
  });

  it.each<Role>(["SUPER_ADMIN", "ADMIN", "HR_MANAGER"])("shows the Employees link to %s", (role) => {
    renderAs(role);

    expect(screen.getByRole("link", { name: "Employees" })).toBeInTheDocument();
  });
});
