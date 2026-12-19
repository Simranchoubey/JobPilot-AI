interface SkillBadgesProps {
  skills: string[];
  variant?: "matched" | "missing" | "neutral";
  maxVisible?: number;
}

const VARIANT_CLASSES = {
  matched: "border-emerald-500/30 bg-emerald-500/10 text-emerald-300",
  missing: "border-amber-500/30 bg-amber-500/10 text-amber-300",
  neutral: "border-slate-700 bg-slate-800/80 text-slate-200",
} as const;

export function SkillBadges({
  skills,
  variant = "neutral",
  maxVisible,
}: SkillBadgesProps) {
  const visible =
    maxVisible !== undefined ? skills.slice(0, maxVisible) : skills;
  const hiddenCount =
    maxVisible !== undefined ? Math.max(0, skills.length - maxVisible) : 0;

  return (
    <ul className="flex flex-wrap gap-1.5" aria-label={`${variant} skills`}>
      {visible.map((skill) => (
        <li
          key={`${variant}-${skill}`}
          className={`inline-flex items-center rounded-md border px-2 py-0.5 text-xs font-medium ${VARIANT_CLASSES[variant]}`}
        >
          {skill}
        </li>
      ))}
      {hiddenCount > 0 ? (
        <li className="inline-flex items-center rounded-md border border-slate-800 bg-slate-900 px-2 py-0.5 text-xs text-slate-400">
          +{hiddenCount} more
        </li>
      ) : null}
    </ul>
  );
}
