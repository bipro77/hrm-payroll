import { AxiosError, type InternalAxiosRequestConfig } from "axios";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { clearAuthSession } from "../auth/authStorage";
import API from "./axios";

const originalAdapter = API.defaults.adapter;
let calls: string[] = [];

function reply(config: InternalAxiosRequestConfig, status: number, data: unknown) {
  const response = { config, status, statusText: String(status), headers: {}, data };
  if (status < 400) return Promise.resolve(response);
  return Promise.reject(new AxiosError("Request failed", undefined, config, null, response));
}

beforeEach(() => {
  calls = [];
});

afterEach(() => {
  API.defaults.adapter = originalAdapter;
  clearAuthSession();
});

describe("401 handling", () => {
  it.each(["/auth/login", "/auth/forgot-password", "/auth/reset-password"])(
    "returns the server's own error from %s without refreshing",
    async (path) => {
      API.defaults.adapter = (config) => {
        calls.push(config.url ?? "");
        return reply(config, 401, { message: "Invalid username or password" });
      };

      await expect(API.post(path, {})).rejects.toMatchObject({
        response: { data: { message: "Invalid username or password" } },
      });
      expect(calls).toEqual([path]);
    }
  );

  it("refreshes the token and retries any other request", async () => {
    let expired = true;
    API.defaults.adapter = (config) => {
      calls.push(config.url ?? "");
      if (config.url === "/auth/refresh") {
        return reply(config, 200, { token: "new-token", expiresIn: 900 });
      }
      if (expired) {
        expired = false;
        return reply(config, 401, {});
      }
      return reply(config, 200, { ok: true });
    };

    const response = await API.get("/employees");

    expect(response.data).toEqual({ ok: true });
    expect(calls).toEqual(["/employees", "/auth/refresh", "/employees"]);
  });
});
