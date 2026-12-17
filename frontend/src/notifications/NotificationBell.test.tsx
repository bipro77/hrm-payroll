import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { MessagingContext, type MessagingApi } from "../messaging/context";
import type { RealtimeEvent } from "../messaging/types";
import NotificationBell from "./NotificationBell";

const api = vi.hoisted(() => ({ fetchNotifications: vi.fn(), markNotificationsRead: vi.fn() }));
vi.mock("./api", () => api);

const NOW = new Date().toISOString();
const leave = { id: 1, type: "LEAVE_REQUESTED", title: "New leave request", body: "Arif asked for leave.",
  link: "/leaves", read: false, createdAt: NOW };
const slip = { id: 2, type: "PAYSLIP_READY", title: "Payslip ready", body: "Your payslip is ready.",
  link: "/my-payslips", read: true, createdAt: NOW };

let listener: ((event: RealtimeEvent) => void) | null = null;

function renderBell() {
  const messaging = { subscribe: (fn: (event: RealtimeEvent) => void) => {
    listener = fn;
    return () => { listener = null; };
  } } as unknown as MessagingApi;
  render(
    <MessagingContext.Provider value={messaging}>
      <MemoryRouter initialEntries={["/start"]}>
        <NotificationBell />
        <Routes>
          <Route path="/start" element={<p>Start page</p>} />
          <Route path="/leaves" element={<p>Leaves page</p>} />
        </Routes>
      </MemoryRouter>
    </MessagingContext.Provider>,
  );
}

describe("NotificationBell", () => {
  beforeEach(() => {
    listener = null;
    api.fetchNotifications.mockReset();
    api.markNotificationsRead.mockReset().mockResolvedValue(undefined);
    api.fetchNotifications.mockResolvedValue({ content: [leave, slip], unread: 1, hasMore: false });
  });

  it("shows how many are unread on the bell", async () => {
    renderBell();

    expect(await screen.findByRole("button", { name: "Notifications, 1 unread" })).toBeInTheDocument();
  });

  it("shows no number when everything has been read", async () => {
    api.fetchNotifications.mockResolvedValue({ content: [slip], unread: 0, hasMore: false });
    renderBell();

    expect(await screen.findByRole("button", { name: "Notifications" })).toBeInTheDocument();
  });

  it("lists the notifications when opened", async () => {
    const user = userEvent.setup();
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    expect(await screen.findByText("New leave request")).toBeInTheDocument();
    expect(screen.getByText("Your payslip is ready.")).toBeInTheDocument();
  });

  it("marks one read and opens its page when clicked", async () => {
    const user = userEvent.setup();
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    await user.click(await screen.findByText("Arif asked for leave."));

    expect(api.markNotificationsRead).toHaveBeenCalledWith([1]);
    expect(await screen.findByText("Leaves page")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Notifications" })).toBeInTheDocument();
  });

  it("does not ask the server again for one that is already read", async () => {
    const user = userEvent.setup();
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    await user.click(await screen.findByText("Your payslip is ready."));

    expect(api.markNotificationsRead).not.toHaveBeenCalled();
  });

  it("marks everything read in one go", async () => {
    const user = userEvent.setup();
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    await user.click(await screen.findByRole("button", { name: /Mark all as read/ }));

    expect(api.markNotificationsRead).toHaveBeenCalledWith();
    expect(await screen.findByRole("button", { name: "Notifications" })).toBeInTheDocument();
  });

  it("loads again when the server announces a new one", async () => {
    renderBell();
    await screen.findByRole("button", { name: "Notifications, 1 unread" });
    api.fetchNotifications.mockResolvedValue({ content: [leave, slip], unread: 3, hasMore: false });

    act(() => listener?.({ name: "notification", data: {} }));

    expect(await screen.findByRole("button", { name: "Notifications, 3 unread" })).toBeInTheDocument();
  });

  it("ignores events that are not about notifications", async () => {
    renderBell();
    await screen.findByRole("button", { name: "Notifications, 1 unread" });
    api.fetchNotifications.mockClear();

    act(() => listener?.({ name: "typing", data: {} }));

    await waitFor(() => expect(api.fetchNotifications).not.toHaveBeenCalled());
  });

  it("says when there is nothing, and when loading failed", async () => {
    const user = userEvent.setup();
    api.fetchNotifications.mockResolvedValue({ content: [], unread: 0, hasMore: false });
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    expect(await screen.findByText("You are all caught up.")).toBeInTheDocument();
  });

  it("does not break the page when loading fails", async () => {
    const user = userEvent.setup();
    api.fetchNotifications.mockRejectedValue(new Error("down"));
    renderBell();
    await user.click(await screen.findByRole("button", { name: /Notifications/ }));

    expect(await screen.findByText("Notifications could not be loaded.")).toBeInTheDocument();
  });
});
