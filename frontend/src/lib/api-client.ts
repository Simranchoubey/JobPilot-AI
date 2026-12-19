import { publicEnv } from "@/lib/env";
import type { CsrfTokenResponse, ProblemDetail } from "@/types/auth";

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly fieldErrors: Record<string, string>;

  constructor(
    status: number,
    message: string,
    title = "Request failed",
    fieldErrors: Record<string, string> = {},
  ) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.title = title;
    this.fieldErrors = fieldErrors;
  }
}

let cachedCsrf: CsrfTokenResponse | null = null;
let csrfPromise: Promise<CsrfTokenResponse> | null = null;

const MUTATING_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"]);

export function clearCachedCsrfToken(): void {
  cachedCsrf = null;
  csrfPromise = null;
}

async function fetchCsrfToken(): Promise<CsrfTokenResponse> {
  if (!csrfPromise) {
    csrfPromise = (async () => {
      const response = await fetch(`${publicEnv.apiBaseUrl}/api/auth/csrf`, {
        method: "GET",
        credentials: "include",
        headers: { Accept: "application/json" },
      });
      if (!response.ok) {
        throw new ApiError(
          response.status,
          "Unable to initialize request security token.",
          "CSRF initialization failed",
        );
      }
      const data = (await response.json()) as CsrfTokenResponse;
      cachedCsrf = data;
      return data;
    })().finally(() => {
      csrfPromise = null;
    });
  }
  return csrfPromise;
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  let payload: ProblemDetail | null = null;
  try {
    payload = (await response.json()) as ProblemDetail;
  } catch {
    payload = null;
  }

  return new ApiError(
    response.status,
    payload?.detail ?? `Request failed with status ${response.status}.`,
    payload?.title ?? "Request failed",
    payload?.fieldErrors ?? {},
  );
}

export async function apiRequest<T>(
  path: string,
  options: RequestInit = {},
  retryOnStaleCsrf = true,
): Promise<T> {
  const method = (options.method ?? "GET").toUpperCase();
  const headers = new Headers(options.headers);
  headers.set("Accept", "application/json");

  if (options.body !== undefined && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  let usedCachedCsrf = false;
  if (MUTATING_METHODS.has(method)) {
    usedCachedCsrf = cachedCsrf !== null;
    const csrf = cachedCsrf ?? (await fetchCsrfToken());
    headers.set(csrf.headerName, csrf.token);
  }

  const response = await fetch(`${publicEnv.apiBaseUrl}${path}`, {
    ...options,
    method,
    headers,
    credentials: "include",
  });

  if (
    response.status === 403 &&
    MUTATING_METHODS.has(method) &&
    usedCachedCsrf &&
    retryOnStaleCsrf
  ) {
    clearCachedCsrfToken();
    return apiRequest<T>(path, options, false);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}
