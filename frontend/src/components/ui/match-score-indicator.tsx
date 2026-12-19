interface MatchScoreIndicatorProps {
  score: number;
  size?: "sm" | "md" | "lg";
  showLabel?: boolean;
}

export function MatchScoreIndicator({
  score,
  size = "md",
  showLabel = false,
}: MatchScoreIndicatorProps) {
  const clamped = Math.max(0, Math.min(100, Math.round(score)));
  const radius = 18;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference - (clamped / 100) * circumference;

  const palette =
    clamped >= 80
      ? { stroke: "#10b981", text: "text-emerald-300", label: "Strong match" }
      : clamped >= 60
        ? { stroke: "#3b82f6", text: "text-blue-300", label: "Good match" }
        : { stroke: "#f59e0b", text: "text-amber-300", label: "Low match" };

  const dimension =
    size === "sm" ? "h-10 w-10" : size === "lg" ? "h-16 w-16" : "h-12 w-12";
  const textSize =
    size === "sm" ? "text-[11px]" : size === "lg" ? "text-base" : "text-xs";

  return (
    <div
      className="inline-flex items-center gap-2.5"
      aria-label={`Match score ${clamped} out of 100, ${palette.label}`}
    >
      <div className={`relative ${dimension} shrink-0`}>
        <svg viewBox="0 0 44 44" className="h-full w-full -rotate-90">
          <circle
            cx="22"
            cy="22"
            r={radius}
            fill="none"
            stroke="#1e293b"
            strokeWidth="4"
          />
          <circle
            cx="22"
            cy="22"
            r={radius}
            fill="none"
            stroke={palette.stroke}
            strokeWidth="4"
            strokeLinecap="round"
            strokeDasharray={circumference}
            strokeDashoffset={offset}
          />
        </svg>
        <span
          className={`absolute inset-0 flex items-center justify-center font-semibold tabular-nums ${textSize} ${palette.text}`}
        >
          {clamped}
        </span>
      </div>
      {showLabel ? (
        <div className="leading-tight">
          <p className={`text-xs font-semibold ${palette.text}`}>
            {palette.label}
          </p>
          <p className="text-[11px] text-slate-400">Sample score</p>
        </div>
      ) : null}
    </div>
  );
}
