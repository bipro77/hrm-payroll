import API from "../api/axios";
import { saveAuthSession } from "./authStorage";
import type { AuthResponse, LoginRequest } from "./types";

export async function login(credentials: LoginRequest) {
  const response = await API.post<AuthResponse>("/auth/login", credentials);
  saveAuthSession(response.data);
  return response.data;
}
