import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import AppSidebar from "./AppSidebar";
import type { Role } from "../auth/types";

const storage = vi.hoisted(() => ({ getRole: vi.fn<() => Role | null>() }));
vi.mock("../auth/authStorage", () => storage);

function renderAs(role: Role) {
  storage.getRole.mockReturnValue(role);
  render(
    <MemoryRouter>
      <AppSidebar visible onVisibleChange={() => {}} />
    </MemoryRouter>,
  );
}

describe("AppSidebar", () => {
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
