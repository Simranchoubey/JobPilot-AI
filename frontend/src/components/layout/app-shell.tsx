"use client";

import { useState } from "react";
import { Header } from "@/components/layout/header";
import { Sidebar } from "@/components/layout/sidebar";
import { MockDataBanner } from "@/components/ui/states";
import { ProtectedRoute } from "@/features/auth/protected-route";
import type { UserRole } from "@/types/auth";

interface AppShellProps {
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
  requiredRole?: UserRole;
  showMockBanner?: boolean;
  children: React.ReactNode;
}

export function AppShell({
  title,
  subtitle,
  actions,
  requiredRole,
  showMockBanner = true,
  children,
}: AppShellProps) {
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <ProtectedRoute requiredRole={requiredRole}>
      <div className="flex min-h-screen bg-[#050914] text-slate-100">
        <Sidebar open={menuOpen} onClose={() => setMenuOpen(false)} />
        <div className="flex min-w-0 flex-1 flex-col">
          <Header
            title={title}
            subtitle={subtitle}
            onOpenMenu={() => setMenuOpen(true)}
            actions={actions}
          />
          <main className="mx-auto w-full max-w-7xl flex-1 space-y-6 px-4 py-6 sm:px-6 lg:px-8">
            {showMockBanner ? <MockDataBanner /> : null}
            {children}
          </main>
        </div>
      </div>
    </ProtectedRoute>
  );
}
