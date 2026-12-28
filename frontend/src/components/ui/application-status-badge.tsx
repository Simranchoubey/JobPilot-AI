import type { ApplicationStatus } from "@/types/workspace";

const STATUS_STYLES: Record<
  ApplicationStatus,
  { label: string; classes: string }
> = {
  SAVED: {
    label: "Saved",
    classes: "border-slate-700 bg-slate-800/80 text-slate-200",
  },
  APPLIED: {
    label: "Applied",
    classes: "border-blue-500/30 bg-blue-500/15 text-blue-300",
  },
  ASSESSMENT: {
    label: "Assessment",
    classes: "border-cyan-500/30 bg-cyan-500/15 text-cyan-300",
  },
  INTERVIEW: {
    label: "Interview",
    classes: "border-indigo-500/30 bg-indigo-500/15 text-indigo-300",
  },
  OFFER: {
    label: "Offer",
    classes: "border-emerald-500/30 bg-emerald-500/15 text-emerald-300",
  },
  REJECTED: {
    label: "Rejected",
    classes: "border-rose-500/30 bg-rose-500/15 text-rose-300",
  },
  WITHDRAWN: {
    label: "Withdrawn",
    classes: "border-slate-700 bg-slate-900 text-slate-400",
  },
  EXPIRED: {
    label: "Expired",
    classes: "border-slate-700 bg-slate-900 text-slate-400",
  },
};

export function ApplicationStatusBadge({
  status,
}: {
  status: ApplicationStatus;
}) {
  const style = STATUS_STYLES[status];
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-medium whitespace-nowrap ${style.classes}`}
    >
      {style.label}
    </span>
  );
}
