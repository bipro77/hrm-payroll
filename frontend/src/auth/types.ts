export type Role = "SUPER_ADMIN" | "ADMIN" | "HR_MANAGER" | "EMPLOYEE";

/** Roles that can manage employees, attendance, payroll and leaves. */
export const MANAGER_ROLES: Role[] = ["SUPER_ADMIN", "ADMIN", "HR_MANAGER"];

/** How a role is written on screen. */
export const ROLE_LABELS: Record<Role, string> = {
  SUPER_ADMIN: "Super Admin",
  ADMIN: "Admin",
  HR_MANAGER: "HR Manager",
  EMPLOYEE: "Employee",
};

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
  /** True while the account still has the temporary password HR chose. */
  mustChangePassword: boolean;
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
  mustChangePassword?: boolean;
  expiresAt: number;
}
