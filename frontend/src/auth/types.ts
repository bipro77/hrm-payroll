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

export interface AuthSession {
  token: string;
  username: string;
  role: Role;
  expiresAt: number;
}
