"use client";

import { useEffect } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "@/features/auth/auth-context";
import { LoadingState } from "@/components/ui/states";
import type { UserRole } from "@/types/auth";

interface ProtectedRouteProps {
  children: React.ReactNode;
  requiredRole?: UserRole;
}

export function ProtectedRoute({
  children,
  requiredRole,
}: ProtectedRouteProps) {
  const { user, isLoading } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (!isLoading && !user) {
      const next = encodeURIComponent(pathname || "/dashboard");
      router.replace(`/login?next=${next}`);
    }
  }, [isLoading, user, pathname, router]);

  if (isLoading) {
    return (
      <div className="mx-auto flex min-h-screen max-w-4xl flex-col justify-center px-6">
        <LoadingState label="Checking authenticated session..." rows={3} />
      </div>
    );
  }

  if (!user) {
    return null;
  }

  if (requiredRole && user.role !== requiredRole) {
    return (
      <main className="mx-auto flex min-h-screen max-w-xl flex-col justify-center px-6">
        <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-6">
          <h1 className="text-lg font-semibold text-amber-200">Access denied</h1>
          <p className="mt-2 text-sm text-amber-100/90">
            This page requires the <span className="font-mono">{requiredRole}</span>{" "}
            role. Your account currently has the{" "}
            <span className="font-mono">{user.role}</span> role.
          </p>
          <Link
            href="/dashboard"
            className="mt-5 inline-flex rounded-lg bg-slate-900 px-3.5 py-2 text-sm font-medium text-white hover:bg-slate-800"
          >
            Return to dashboard
          </Link>
        </div>
      </main>
    );
  }

  return <>{children}</>;
}
