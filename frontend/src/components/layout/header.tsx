"use client";

import { IconMenu } from "@/components/ui/icons";

interface HeaderProps {
  title: string;
  subtitle?: string;
  onOpenMenu: () => void;
  actions?: React.ReactNode;
}

export function Header({ title, subtitle, onOpenMenu, actions }: HeaderProps) {
  return (
    <header className="sticky top-0 z-30 border-b border-slate-800/80 bg-[#050914]/90 backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
        <div className="flex min-w-0 items-center gap-3">
          <button
            type="button"
            onClick={onOpenMenu}
            aria-label="Open navigation menu"
            className="rounded-lg border border-slate-800 bg-[#0a1122] p-2 text-slate-300 hover:bg-slate-800 hover:text-white focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none lg:hidden"
          >
            <IconMenu className="h-4 w-4" />
          </button>
          <div className="min-w-0">
            <h1 className="truncate text-lg font-semibold tracking-tight text-slate-50">
              {title}
            </h1>
            {subtitle ? (
              <p className="hidden truncate text-xs text-slate-400 sm:block">
                {subtitle}
              </p>
            ) : null}
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-2.5">{actions}</div>
      </div>
    </header>
  );
}
