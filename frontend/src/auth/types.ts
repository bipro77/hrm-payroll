export type Role = "SUPER_ADMIN" | "ADMIN" | "HR_MANAGER" | "EMPLOYEE";

export interface LoginRequest {
  username: string;
  password: string;
}

export interface AuthResponse {
  token: string;
  tokenType: "Bearer";
  expiresIn: number;
  username: string;
  role: Role;
}

export interface RefreshResponse {
  token: string;
  tokenType: "Bearer";
  expiresIn: number;
}

/** Only non-sensitive metadata kept in localStorage — token never leaves memory. */
export interface AuthSession {
  username: string;
  role: Role;
  expiresAt: number;
}
