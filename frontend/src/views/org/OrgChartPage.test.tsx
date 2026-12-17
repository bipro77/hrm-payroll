import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import OrgChartPage from "./OrgChartPage";

const api = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock("../../api/axios", () => ({ default: api }));

const chart = [
  { id: 1, name: "Nadia Karim", designation: "HR Manager", department: "HR", managerId: null },
  { id: 2, name: "Arif Hossain", designation: "Software Engineer", department: "IT", managerId: 1 },
  { id: 3, name: "Imran Chowdhury", designation: "QA Engineer", department: "IT", managerId: 2 },
];

describe("OrgChartPage", () => {
  beforeEach(() => {
    api.get.mockReset();
  });

  it("shows everyone with their title, and how many people there are", async () => {
    api.get.mockResolvedValue({ data: chart });
    render(<OrgChartPage />);

    expect(await screen.findByText("Nadia Karim")).toBeInTheDocument();
    expect(screen.getByText("Imran Chowdhury")).toBeInTheDocument();
    expect(screen.getByText("QA Engineer")).toBeInTheDocument();
    expect(screen.getByText("3 people")).toBeInTheDocument();
    expect(api.get).toHaveBeenCalledWith("/org-chart");
  });

  it("hides and shows the people under someone", async () => {
    const user = userEvent.setup();
    api.get.mockResolvedValue({ data: chart });
    render(<OrgChartPage />);
    await screen.findByText("Nadia Karim");

    await user.click(screen.getByRole("button", { name: /Hide the 1 reporting to Arif Hossain/ }));
    expect(screen.queryByText("Imran Chowdhury")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Show the 1 reporting to Arif Hossain/ }));
    expect(screen.getByText("Imran Chowdhury")).toBeInTheDocument();
  });

  it("offers no toggle to someone with nobody under them", async () => {
    api.get.mockResolvedValue({ data: chart });
    render(<OrgChartPage />);
    const card = (await screen.findByText("Imran Chowdhury")).closest(".org-card") as HTMLElement;

    expect(within(card).queryByRole("button")).not.toBeInTheDocument();
  });

  it("says so when there are no employees", async () => {
    api.get.mockResolvedValue({ data: [] });
    render(<OrgChartPage />);

    expect(await screen.findByText("No employees yet.")).toBeInTheDocument();
  });

  it("shows an error instead of an empty chart when loading fails", async () => {
    api.get.mockRejectedValue(new Error("down"));
    render(<OrgChartPage />);

    expect(await screen.findByText("The org chart could not be loaded.")).toBeInTheDocument();
  });
});
