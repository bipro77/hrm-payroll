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
// The bell loads from the server and has its own tests.
vi.mock("../notifications/NotificationBell", () => ({ default: () => null }));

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

  it("names the signed-in user and their role, and leaves navigation to the sidebar", () => {
    renderAs("HR_MANAGER");

    expect(screen.getByText("someone")).toBeInTheDocument();
    expect(screen.getByText("| HR Manager")).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Dashboard" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Employees" })).not.toBeInTheDocument();
  });
});
