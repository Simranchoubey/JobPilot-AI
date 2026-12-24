"use client";

import { useState } from "react";
import {
  analyzeJobSkillGaps,
  evaluateInternshipEligibility,
} from "@/features/jobs/job-insights-api";
import type {
  CandidateInsightsRequest,
  InternshipEligibilityResponse,
  SkillGapResponse,
} from "@/types/job-insights";

export function JobInsightsPanel({ jobId }: { jobId: string }) {
  const [resumeText, setResumeText] = useState("");
  const [confirmedMissing, setConfirmedMissing] = useState("");
  const [skillInventoryComplete, setSkillInventoryComplete] = useState(false);
  const [skillResult, setSkillResult] = useState<SkillGapResponse | null>(null);
  const [eligibilityResult, setEligibilityResult] =
    useState<InternshipEligibilityResponse | null>(null);
  const [skillError, setSkillError] = useState<string | null>(null);
  const [eligibilityError, setEligibilityError] = useState<string | null>(null);
  const [running, setRunning] = useState<"skills" | "eligibility" | null>(null);

  function requestBody(): CandidateInsightsRequest {
    return {
      resumeText,
      confirmedMissingSkills: confirmedMissing
        .split(",")
        .map((skill) => skill.trim())
        .filter(Boolean),
      skillInventoryComplete,
    };
  }

  async function analyzeSkills() {
    setRunning("skills");
    setSkillError(null);
    try {
      setSkillResult(await analyzeJobSkillGaps(jobId, requestBody()));
    } catch (error) {
      setSkillError(error instanceof Error ? error.message : "Skill analysis failed.");
    } finally {
      setRunning(null);
    }
  }

  async function evaluateEligibility() {
    setRunning("eligibility");
    setEligibilityError(null);
    try {
      setEligibilityResult(await evaluateInternshipEligibility(jobId, requestBody()));
    } catch (error) {
      setEligibilityError(
        error instanceof Error ? error.message : "Eligibility check failed.",
      );
    } finally {
      setRunning(null);
    }
  }

  return (
    <section className="space-y-5 rounded-xl border border-slate-800 bg-[#0f172a] p-6">
      <div>
        <h2 className="text-base font-semibold text-white">Career insights</h2>
        <p className="mt-1 text-sm text-slate-400">
          Both checks use your saved profile skills. Paste resume text to include
          skills that are not in your profile.
        </p>
      </div>

      <div className="grid gap-4">
        <label className="grid gap-2 text-sm text-slate-200">
          Resume text (optional)
          <textarea
            value={resumeText}
            onChange={(event) => setResumeText(event.target.value)}
            maxLength={200000}
            rows={5}
            placeholder="Paste relevant resume text here"
            className="w-full rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-sm text-white placeholder:text-slate-500"
          />
        </label>
        <label className="grid gap-2 text-sm text-slate-200">
          Skills you have confirmed you do not have (comma separated)
          <input
            value={confirmedMissing}
            onChange={(event) => setConfirmedMissing(event.target.value)}
            maxLength={1200}
            placeholder="For example: Kubernetes, Terraform"
            className="w-full rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-sm text-white placeholder:text-slate-500"
          />
        </label>
        <label className="flex items-start gap-2 text-sm text-slate-300">
          <input
            type="checkbox"
            checked={skillInventoryComplete}
            onChange={(event) => setSkillInventoryComplete(event.target.checked)}
            className="mt-1 accent-blue-500"
          />
          I have reviewed my profile skills and it lists all skills I currently have.
          Unlisted job skills can then count as unmet.
        </label>
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <article className="rounded-lg border border-slate-800 bg-[#0a1122] p-4">
          <h3 className="font-medium text-white">Skill gap analyzer</h3>
          <p className="mt-1 text-xs text-slate-400">
            Skills missing from resume text are marked “not mentioned,” not assumed absent.
          </p>
          <button
            type="button"
            onClick={() => void analyzeSkills()}
            disabled={running !== null}
            className="mt-4 rounded-lg bg-blue-600 px-3 py-2 text-sm font-medium text-white disabled:opacity-60"
          >
            {running === "skills" ? "Analyzing..." : "Analyze skill gaps"}
          </button>
          {skillError ? <p role="alert" className="mt-3 text-sm text-rose-300">{skillError}</p> : null}
          {skillResult ? <SkillGapResult result={skillResult} /> : null}
        </article>

        <article className="rounded-lg border border-slate-800 bg-[#0a1122] p-4">
          <h3 className="font-medium text-white">Internship eligibility</h3>
          <p className="mt-1 text-xs text-slate-400">
            Explicit criteria use rule-based checks. Unknown profile details need verification.
          </p>
          <button
            type="button"
            onClick={() => void evaluateEligibility()}
            disabled={running !== null}
            className="mt-4 rounded-lg bg-emerald-600 px-3 py-2 text-sm font-medium text-white disabled:opacity-60"
          >
            {running === "eligibility" ? "Checking..." : "Check eligibility"}
          </button>
          {eligibilityError ? (
            <p role="alert" className="mt-3 text-sm text-rose-300">{eligibilityError}</p>
          ) : null}
          {eligibilityResult ? <EligibilityResult result={eligibilityResult} /> : null}
        </article>
      </div>
    </section>
  );
}

function SkillGapResult({ result }: { result: SkillGapResponse }) {
  return (
    <div className="mt-4 space-y-3 text-sm">
      <p className="text-slate-300">
        Matched: {result.matched_skills.length ? result.matched_skills.join(", ") : "None found"}
      </p>
      <p className="font-medium text-slate-200">Important missing skills</p>
      <SkillList items={result.important_missing_skills} empty="No required skill gaps found." />
      <p className="font-medium text-slate-200">Optional skills</p>
      <SkillList items={result.optional_skills} empty="No optional skills listed." />
      {result.suggested_learning_topics.length > 0 ? (
        <StringList title="Learning topics" items={result.suggested_learning_topics} />
      ) : null}
      {result.project_recommendations.length > 0 ? (
        <StringList title="Project ideas" items={result.project_recommendations} />
      ) : null}
      <p className="text-xs text-slate-400">{result.note}</p>
    </div>
  );
}

function SkillList({
  items,
  empty,
}: {
  items: SkillGapResponse["missing_skills"];
  empty: string;
}) {
  if (!items.length) return <p className="text-xs text-slate-400">{empty}</p>;
  return (
    <ul className="space-y-1">
      {items.map((item) => (
        <li key={`${item.name}-${item.importance}`} className="text-slate-300">
          {item.name} <span className="text-xs text-slate-500">({item.evidence_status.replaceAll("_", " ")})</span>
        </li>
      ))}
    </ul>
  );
}

function EligibilityResult({ result }: { result: InternshipEligibilityResponse }) {
  return (
    <div className="mt-4 space-y-3">
      <p className={`font-semibold ${
        result.status === "ELIGIBLE" ? "text-emerald-300" :
          result.status === "NOT_ELIGIBLE" ? "text-rose-300" : "text-amber-300"
      }`}>
        {result.status.replaceAll("_", " ")}
      </p>
      <p className="text-sm text-slate-300">{result.explanation}</p>
      <ul className="space-y-2">
        {result.reasons.map((reason, index) => (
          <li key={`${reason.criterion}-${index}`} className="text-xs text-slate-300">
            <span className="font-medium">{reason.criterion}: {reason.status.replaceAll("_", " ")}</span>
            <span className="block text-slate-400">{reason.explanation}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

function StringList({ title, items }: { title: string; items: string[] }) {
  return (
    <div>
      <p className="font-medium text-slate-200">{title}</p>
      <ul className="mt-1 list-disc space-y-1 pl-5 text-xs text-slate-300">
        {items.map((item) => <li key={item}>{item}</li>)}
      </ul>
    </div>
  );
}
