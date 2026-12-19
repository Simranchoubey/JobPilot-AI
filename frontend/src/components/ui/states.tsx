import { IconAlertTriangle } from "@/components/ui/icons";

export function MockDataBanner({
  message = "Sample data only: job listings, match scores, resumes, and ingestion logs shown here are mock UI data, not live API results.",
}: {
  message?: string;
}) {
  return (
    <div
      role="note"
      className="flex items-start gap-2.5 rounded-lg border border-blue-500/25 bg-blue-500/10 px-3.5 py-2.5 text-xs text-blue-200"
    >
      <span className="mt-0.5 inline-flex shrink-0 rounded bg-blue-500/20 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wide text-blue-300">
        Mock data
      </span>
      <p className="leading-relaxed text-blue-200/90">{message}</p>
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-700 bg-[#0a1122] px-6 py-14 text-center">
      <h3 className="text-base font-semibold text-slate-100">{title}</h3>
      <p className="mt-2 max-w-md text-sm text-slate-400">{description}</p>
      {action ? <div className="mt-5">{action}</div> : null}
    </div>
  );
}

export function LoadingState({
  label = "Loading data...",
  rows = 3,
}: {
  label?: string;
  rows?: number;
}) {
  return (
    <div role="status" aria-live="polite" className="space-y-3">
      <span className="sr-only">{label}</span>
      {Array.from({ length: rows }).map((_, index) => (
        <div
          key={index}
          className="h-24 animate-pulse rounded-xl border border-slate-800 bg-slate-900/70"
        />
      ))}
    </div>
  );
}

export function ErrorState({
  title = "Something went wrong",
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="flex flex-col items-start gap-3 rounded-xl border border-rose-500/30 bg-rose-500/10 p-5 text-rose-200"
    >
      <div className="flex items-center gap-2">
        <IconAlertTriangle className="h-4 w-4 shrink-0 text-rose-400" />
        <h3 className="text-sm font-semibold">{title}</h3>
      </div>
      <p className="text-sm text-rose-200/90">{message}</p>
      {onRetry ? (
        <button
          type="button"
          onClick={onRetry}
          className="rounded-md border border-rose-400/40 bg-rose-500/15 px-3 py-1.5 text-xs font-medium text-rose-100 hover:bg-rose-500/25 focus-visible:ring-2 focus-visible:ring-rose-400 focus-visible:outline-none"
        >
          Try again
        </button>
      ) : null}
    </div>
  );
}
