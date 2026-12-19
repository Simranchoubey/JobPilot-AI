"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import {
  ApiError,
  apiRequest,
  clearCachedCsrfToken,
} from "@/lib/api-client";
import type { AuthUser } from "@/types/auth";

interface RegisterInput {
  fullName: string;
  email: string;
  password: string;
}

interface LoginInput {
  email: string;
  password: string;
}

interface AuthContextValue {
  user: AuthUser | null;
  isLoading: boolean;
  login: (input: LoginInput) => Promise<AuthUser>;
  register: (input: RegisterInput) => Promise<AuthUser>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<AuthUser | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

// Deduplicates concurrent refresh calls (for example under React StrictMode) so
// rotated refresh cookies are never replayed against the backend in parallel.
let inFlightSessionLookup: Promise<AuthUser | null> | null = null;

async function fetchCurrentOrRefreshedUser(): Promise<AuthUser | null> {
  if (!inFlightSessionLookup) {
    inFlightSessionLookup = (async () => {
      try {
        return await apiRequest<AuthUser>("/api/auth/me");
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          try {
            return await apiRequest<AuthUser>("/api/auth/refresh", {
              method: "POST",
            });
          } catch {
            return null;
          }
        }
        return null;
      }
    })().finally(() => {
      inFlightSessionLookup = null;
    });
  }
  return inFlightSessionLookup;
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const refreshUser = useCallback(async (): Promise<AuthUser | null> => {
    try {
      const resolved = await fetchCurrentOrRefreshedUser();
      setUser(resolved);
      return resolved;
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    void refreshUser();
  }, [refreshUser]);

  const login = useCallback(async (input: LoginInput): Promise<AuthUser> => {
    const loggedIn = await apiRequest<AuthUser>("/api/auth/login", {
      method: "POST",
      body: JSON.stringify(input),
    });
    setUser(loggedIn);
    return loggedIn;
  }, []);

  const register = useCallback(
    async (input: RegisterInput): Promise<AuthUser> => {
      const created = await apiRequest<AuthUser>("/api/auth/register", {
        method: "POST",
        body: JSON.stringify(input),
      });
      setUser(created);
      return created;
    },
    [],
  );

  const logout = useCallback(async (): Promise<void> => {
    try {
      await apiRequest<void>("/api/auth/logout", { method: "POST" });
    } finally {
      clearCachedCsrfToken();
      setUser(null);
    }
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({ user, isLoading, login, register, logout, refreshUser }),
    [user, isLoading, login, register, logout, refreshUser],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider.");
  }
  return context;
}
