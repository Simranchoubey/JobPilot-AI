export type UserRole = "CANDIDATE" | "ADMIN";

export type AccountStatus =
  | "ACTIVE"
  | "SUSPENDED"
  | "PENDING_VERIFICATION"
  | "DELETED";

export interface AuthUser {
  id: string;
  email: string;
  fullName: string;
  role: UserRole;
  accountStatus: AccountStatus;
  createdAt: string;
}

export interface CsrfTokenResponse {
  headerName: string;
  token: string;
}

export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  fieldErrors?: Record<string, string>;
}
