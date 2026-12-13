import { AxiosError, type AxiosResponse } from "axios";
import { describe, expect, it } from "vitest";
import { getApiErrorMessage } from "./errors";

const FALLBACK = "Could not save the employee.";
const SERVER_DOWN = "Cannot reach the server. Check your connection and try again in a moment.";

function httpError(status: number, data?: unknown): AxiosError {
  const response = { status, data, statusText: "", headers: {}, config: {} } as AxiosResponse;
  return new AxiosError("Request failed", String(status), undefined, undefined, response);
}

describe("getApiErrorMessage", () => {
  it("shows the message the backend put in its error body", () => {
    const err = httpError(409, { status: 409, error: "Conflict", message: "An employee with this email already exists" });
    expect(getApiErrorMessage(err, FALLBACK)).toBe("An employee with this email already exists");
  });

  it("ignores a blank backend message and falls back", () => {
    expect(getApiErrorMessage(httpError(400, { message: "   " }), FALLBACK)).toBe(FALLBACK);
  });

  it("says the server is unreachable when there is no response at all", () => {
    const networkError = new AxiosError("Network Error", "ERR_NETWORK");
    expect(getApiErrorMessage(networkError, FALLBACK)).toBe(SERVER_DOWN);
  });

  it.each([502, 503, 504])("says the server is unreachable for gateway status %i", (status) => {
    expect(getApiErrorMessage(httpError(status), FALLBACK)).toBe(SERVER_DOWN);
  });

  it("uses the page-specific fallback for other statuses without a message", () => {
    expect(getApiErrorMessage(httpError(500), FALLBACK)).toBe(FALLBACK);
  });

  it("prefers the backend message over the gateway text", () => {
    expect(getApiErrorMessage(httpError(503, { message: "Down for maintenance" }), FALLBACK)).toBe(
      "Down for maintenance",
    );
  });

  it("uses the fallback for errors that are not axios errors", () => {
    expect(getApiErrorMessage(new Error("boom"), FALLBACK)).toBe(FALLBACK);
    expect(getApiErrorMessage("nope", FALLBACK)).toBe(FALLBACK);
  });
});
