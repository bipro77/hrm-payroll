import { render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import MessagingProvider from "./MessagingProvider";
import { useMessaging } from "./context";

const mocks = vi.hoisted(() => ({
  fetchKeys: vi.fn(),
  saveKeys: vi.fn(),
  fetchConversations: vi.fn(),
  peekPassword: vi.fn<() => string | null>(),
  forgetPassword: vi.fn(),
  loadIdentity: vi.fn(),
  saveIdentity: vi.fn(),
}));

vi.mock("./api", () => ({
  fetchKeys: mocks.fetchKeys,
  saveKeys: mocks.saveKeys,
  fetchConversations: mocks.fetchConversations,
  fetchLiveCalls: vi.fn().mockResolvedValue([]),
}));
vi.mock("./events", () => ({ openEventStream: () => () => {} }));
vi.mock("./handoff", () => ({ peekPassword: mocks.peekPassword, forgetPassword: mocks.forgetPassword }));
vi.mock("./keyStore", () => ({ loadIdentity: mocks.loadIdentity, saveIdentity: mocks.saveIdentity }));
vi.mock("./crypto", () => ({
  createIdentity: vi.fn().mockResolvedValue({
    bundle: { publicKey: "pub", salt: "s", iterations: 1, wrapped: "w" },
    privateKey: {} as CryptoKey,
  }),
  openIdentity: vi.fn(),
  deriveCallKey: vi.fn(),
}));
vi.mock("../auth/authStorage", () => ({ getUsername: () => "admin", getAccessToken: () => "t" }));
vi.mock("../components/toast-context", () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }));
vi.mock("../views/calls/IncomingCall", () => ({ default: () => null }));

function Probe() {
  const { status, autoError } = useMessaging();
  return <div>{`status:${status}`}{autoError && <span>{`error:${autoError}`}</span>}</div>;
}

function renderProvider() {
  return render(<MessagingProvider><Probe /></MessagingProvider>);
}

describe("MessagingProvider key setup at sign-in", () => {
  beforeEach(() => {
    Object.values(mocks).forEach((m) => m.mockReset());
    mocks.fetchKeys.mockResolvedValue(null);
    mocks.saveKeys.mockResolvedValue({});
    mocks.fetchConversations.mockResolvedValue([]);
    mocks.loadIdentity.mockResolvedValue(undefined);
    mocks.saveIdentity.mockResolvedValue(undefined);
    mocks.peekPassword.mockReturnValue("Sign#In1pass");
  });

  it("creates the keys with the sign-in password without asking", async () => {
    renderProvider();

    expect(await screen.findByText("status:ready")).toBeInTheDocument();
    expect(mocks.saveKeys).toHaveBeenCalledTimes(1);
  });

  it("stays ready when the conversation list cannot be fetched right after", async () => {
    mocks.fetchConversations.mockRejectedValue(new Error("boom"));
    renderProvider();

    expect(await screen.findByText("status:ready")).toBeInTheDocument();
    await waitFor(() => expect(mocks.fetchConversations).toHaveBeenCalled());
    expect(screen.queryByText("status:setup")).not.toBeInTheDocument();
  });

  it("asks, and says why, when the keys cannot be saved", async () => {
    mocks.saveKeys.mockRejectedValue(new Error("The server refused the keys"));
    renderProvider();

    expect(await screen.findByText("status:setup")).toBeInTheDocument();
    expect(screen.getByText("error:The server refused the keys")).toBeInTheDocument();
  });

  it("asks without an error when the sign-in password is not at hand", async () => {
    mocks.peekPassword.mockReturnValue(null);
    renderProvider();

    expect(await screen.findByText("status:setup")).toBeInTheDocument();
    expect(screen.queryByText(/^error:/)).not.toBeInTheDocument();
  });
});
