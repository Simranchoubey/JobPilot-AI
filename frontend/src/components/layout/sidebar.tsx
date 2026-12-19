"use client";

import { useEffect } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  IconBookmark,
  IconCompass,
  IconFileText,
  IconGrid,
  IconKanban,
  IconLogOut,
  IconSettings,
  IconShield,
  IconSparkles,
  IconX,
} from "@/components/ui/icons";
import { useAuth } from "@/features/auth/auth-context";

interface SidebarProps {
  open: boolean;
  onClose: () => void;
}

const PRIMARY_NAV = [
  { href: "/dashboard", label: "Dashboard", icon: IconGrid },
  { href: "/jobs", label: "Discover jobs", icon: IconCompass },
  { href: "/recommended", label: "Recommended", icon: IconSparkles },
  { href: "/resumes", label: "Resume manager", icon: IconFileText },
  { href: "/applications", label: "Applications", icon: IconKanban },
  { href: "/saved", label: "Saved jobs", icon: IconBookmark },
  { href: "/settings", label: "Settings", icon: IconSettings },
];

export function Sidebar({ open, onClose }: SidebarProps) {
  const pathname = usePathname();
  const router = useRouter();
  const { user, logout } = useAuth();

  useEffect(() => {
    if (!open) {
      return;
    }
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        onClose();
      }
    }
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [open, onClose]);

  async function handleLogout() {
    await logout();
    router.replace("/login");
  }

  const navItems =
    user?.role === "ADMIN"
      ? [
          ...PRIMARY_NAV,
          { href: "/admin", label: "Admin dashboard", icon: IconShield },
        ]
      : PRIMARY_NAV;

  const content = (
    <div className="flex h-full flex-col bg-[#0a1122] text-slate-200">
      <div className="flex h-16 items-center justify-between border-b border-slate-800/80 px-5">
        <Link
          href="/dashboard"
          className="flex items-center gap-2.5 text-base font-semibold tracking-tight text-white"
        >
          <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600 text-xs font-bold text-white shadow-sm">
            JP
          </span>
          <span>JobPilot AI</span>
        </Link>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close navigation menu"
          className="rounded-md p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
        >
          <IconX className="h-5 w-5" />
        </button>
      </div>

      <nav aria-label="Primary" className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {navItems.map((item) => {
          const active =
            pathname === item.href || pathname.startsWith(`${item.href}/`);
          const Icon = item.icon;
          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={onClose}
              aria-current={active ? "page" : undefined}
              className={`flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none ${
                active
                  ? "bg-blue-600/20 text-blue-200 ring-1 ring-inset ring-blue-500/35"
                  : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
              }`}
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{item.label}</span>
            </Link>
          );
        })}
      </nav>

      <div className="border-t border-slate-800/80 p-3">
        {user ? (
          <div className="rounded-lg border border-slate-800 bg-[#0f172a] p-3">
            <p className="truncate text-sm font-medium text-slate-100">
              {user.fullName}
            </p>
            <p className="truncate text-xs text-slate-400">{user.email}</p>
            <div className="mt-2.5 flex items-center justify-between gap-2">
              <span className="inline-flex rounded bg-blue-500/15 px-2 py-0.5 font-mono text-[10px] font-semibold text-blue-300">
                {user.role}
              </span>
              <button
                type="button"
                onClick={handleLogout}
                className="inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs font-medium text-slate-300 hover:bg-slate-800 hover:text-white focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none"
              >
                <IconLogOut className="h-3.5 w-3.5" />
                Sign out
              </button>
            </div>
          </div>
        ) : null}
      </div>
    </div>
  );

  return (
    <>
      {/* Desktop sidebar */}
      <aside className="hidden w-64 shrink-0 border-r border-slate-800/80 lg:block">
        <div className="sticky top-0 h-screen">{content}</div>
      </aside>

      {/* Mobile drawer */}
      {open ? (
        <div
          className="fixed inset-0 z-40 flex lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Navigation menu"
        >
          <div
            className="fixed inset-0 bg-black/70 backdrop-blur-xs"
            onClick={onClose}
            aria-hidden="true"
          />
          <div className="relative z-50 w-72 max-w-[85vw] border-r border-slate-800 shadow-2xl">
            {content}
          </div>
        </div>
      ) : null}
    </>
  );
}
