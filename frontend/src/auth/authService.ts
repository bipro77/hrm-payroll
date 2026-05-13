import API from "../api/axios";
import { clearAuthSession, saveAuthSession, updateAccessToken } from "./authStorage";
import type { AuthResponse, LoginRequest, RefreshResponse } from "./types";

export async function login(credentials: LoginRequest): Promise<AuthResponse> {
  const response = await API.post<AuthResponse>("/auth/login", credentials);
  saveAuthSession(response.data);
  return response.data;
}

export async function refreshAccessToken(): Promise<RefreshResponse> {
  // Credentials must be included so the browser sends the refreshToken cookie
  const response = await API.post<RefreshResponse>(
    "/auth/refresh",
    {},
    { withCredentials: true, _skipRefresh: true } as never
  );
  updateAccessToken(response.data.token, response.data.expiresIn);
  return response.data;
}

export async function forgotPassword(email: string): Promise<void> {
  await API.post("/auth/forgot-password", { email });
}

export async function resetPassword(token: string, newPassword: string): Promise<void> {
  await API.post("/auth/reset-password", { token, newPassword });
}

export async function changePassword(
  currentPassword: string,
  newPassword: string,
  confirmPassword: string
): Promise<void> {
  await API.post("/auth/change-password", { currentPassword, newPassword, confirmPassword });
}

export async function logout(): Promise<void> {
  try {
    await API.post("/auth/logout", {}, { withCredentials: true });
  } finally {
    clearAuthSession();
  }
}
