import Link from "next/link";
import {
  IconCheckCircle,
  IconCompass,
  IconFileText,
  IconKanban,
  IconShield,
  IconSparkles,
} from "@/components/ui/icons";

const WORKFLOW_STEPS = [
  "Discover jobs",
  "Analyze match",
  "Check eligibility",
  "Improve resume",
  "Apply on source",
  "Track progress",
];

const FEATURES = [
  {
    icon: IconCompass,
    title: "Multi-source aggregation",
    description:
      "Unifies Greenhouse, Lever, and Ashby public boards with manual job-description submission and original source attribution.",
  },
  {
    icon: IconSparkles,
    title: "Explainable matching & gaps",
    description:
      "Breaks match scores into skill overlap, semantic similarity, and experience fit so you see which skills are missing.",
  },
  {
    icon: IconCheckCircle,
    title: "Eligibility verification",
    description:
      "Checks graduation year, degree, CGPA, and location rules first, flagging unclear postings for manual review.",
  },
  {
    icon: IconFileText,
    title: "Resume workspace",
    description:
      "Keeps resume versions organized with parsed skills and targeted improvement suggestions without overwriting originals.",
  },
  {
    icon: IconShield,
    title: "Suspicious job signals",
    description:
      "Surfaces transparent risk checks such as upfront fee wording, off-platform-only contacts, and personal email domains.",
  },
  {
    icon: IconKanban,
    title: "Application tracker",
    description:
      "Manages saved roles, applied stages, interview notes, and follow-up dates from a single responsive workspace.",
  },
];

export default function LandingPage() {
  return (
    <div className="min-h-screen bg-[#050914] text-slate-100">
      <header className="border-b border-slate-800/80 bg-[#050914]/90 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <Link
            href="/"
            className="flex items-center gap-2.5 text-base font-semibold tracking-tight text-white"
          >
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600 text-xs font-bold text-white">
              JP
            </span>
            <span>JobPilot AI</span>
          </Link>
          <nav aria-label="Landing navigation" className="flex items-center gap-3">
            <Link
              href="/login"
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-300 hover:text-white focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none"
            >
              Sign in
            </Link>
            <Link
              href="/register"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-sm font-medium text-white shadow-sm hover:bg-blue-500 focus-visible:ring-2 focus-visible:ring-blue-400 focus-visible:outline-none"
            >
              Get started
            </Link>
          </nav>
        </div>
      </header>

      <main>
        <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-24 lg:px-8">
          <div className="max-w-3xl">
            <p className="inline-flex items-center gap-2 rounded-full border border-blue-500/30 bg-blue-500/10 px-3 py-1 text-xs font-medium text-blue-300">
              Engineering workspace · Cookie-based auth connected
            </p>
            <h1 className="mt-5 text-4xl font-semibold tracking-tight text-white sm:text-5xl">
              Discover roles, inspect fit, and track every application in one
              place.
            </h1>
            <p className="mt-5 text-base leading-relaxed text-slate-300 sm:text-lg">
              JobPilot AI aggregates public company job boards alongside manual
              submissions, preserves original apply links, and organizes your
              resumes, eligibility checks, and interview pipeline.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link
                href="/register"
                className="rounded-lg bg-blue-600 px-5 py-2.5 text-sm font-medium text-white hover:bg-blue-500 focus-visible:ring-2 focus-visible:ring-blue-400 focus-visible:outline-none"
              >
                Create candidate account
              </Link>
              <Link
                href="/login"
                className="rounded-lg border border-slate-700 bg-[#0f172a] px-5 py-2.5 text-sm font-medium text-slate-100 hover:border-slate-600 hover:bg-slate-800 focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none"
              >
                Sign in to workspace
              </Link>
            </div>
            <p className="mt-4 text-xs text-slate-400">
              Job search, application tracking, and admin operations use the
              backend. The resume manager and some workspace previews still use
              sample data.
            </p>
          </div>

          <div className="mt-12 rounded-xl border border-slate-800 bg-[#0a1122] p-4 sm:p-5">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              Core workflow
            </p>
            <ol className="mt-3 grid gap-2 sm:grid-cols-3 lg:grid-cols-6">
              {WORKFLOW_STEPS.map((step, index) => (
                <li
                  key={step}
                  className="flex items-center gap-2 rounded-lg border border-slate-800/90 bg-[#0f172a] px-3 py-2 text-xs font-medium text-slate-200"
                >
                  <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-blue-600/20 font-mono text-[10px] font-semibold text-blue-300">
                    {index + 1}
                  </span>
                  <span>{step}</span>
                </li>
              ))}
            </ol>
          </div>
        </section>

        <section className="border-t border-slate-800/80 bg-[#070d1b] py-16">
          <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
            <h2 className="text-2xl font-semibold tracking-tight text-white">
              Built as a maintainable career platform
            </h2>
            <p className="mt-2 max-w-2xl text-sm text-slate-400">
              Every module separates presentation, REST security, relational
              constraints, and future AI analysis.
            </p>

            <div className="mt-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {FEATURES.map((feature) => {
                const Icon = feature.icon;
                return (
                  <article
                    key={feature.title}
                    className="rounded-xl border border-slate-800 bg-[#0f172a] p-5"
                  >
                    <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-blue-500/25 bg-blue-500/10 text-blue-300">
                      <Icon className="h-4 w-4" />
                    </div>
                    <h3 className="mt-4 text-sm font-semibold text-white">
                      {feature.title}
                    </h3>
                    <p className="mt-1.5 text-sm leading-relaxed text-slate-400">
                      {feature.description}
                    </p>
                  </article>
                );
              })}
            </div>
          </div>
        </section>

        <section className="border-t border-slate-800/80 py-14">
          <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
            <div className="rounded-xl border border-slate-800 bg-[#0a1122] p-6 sm:flex sm:items-center sm:justify-between sm:gap-6">
              <div>
                <h2 className="text-base font-semibold text-white">
                  Source attribution and compliance first
                </h2>
                <p className="mt-1 max-w-2xl text-sm text-slate-400">
                  Automated connectors prioritize public APIs from Greenhouse,
                  Lever, and Ashby. User-submitted links from LinkedIn, Naukri,
                  Foundit, and Instahyre support manual job descriptions without
                  bypassing platform protections.
                </p>
              </div>
              <Link
                href="/register"
                className="mt-4 inline-flex shrink-0 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500 sm:mt-0"
              >
                Open workspace
              </Link>
            </div>
          </div>
        </section>
      </main>

      <footer className="border-t border-slate-800/80 py-6 text-center text-xs text-slate-500">
        JobPilot AI · Next.js, Spring Boot, PostgreSQL, and FastAPI architecture.
      </footer>
    </div>
  );
}
