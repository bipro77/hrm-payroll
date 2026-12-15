import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import EmptyState from "./EmptyState";
import TableSkeleton from "./TableSkeleton";

describe("EmptyState", () => {
  it("shows the title, the hint and the action", () => {
    render(<EmptyState title="No employees yet." hint="Add the first one." action={<button>Add employee</button>} />);

    expect(screen.getByText("No employees yet.")).toBeInTheDocument();
    expect(screen.getByText("Add the first one.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Add employee" })).toBeInTheDocument();
  });

  it("shows only the title when there is nothing else", () => {
    render(<EmptyState title="No payslips found" />);

    expect(screen.getByText("No payslips found")).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});

describe("TableSkeleton", () => {
  it("announces that content is loading", () => {
    render(<TableSkeleton rows={3} />);

    expect(screen.getByRole("status", { name: "Loading" })).toHaveAttribute("aria-busy", "true");
  });
});
