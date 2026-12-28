import re

from app.models.resume_improvement import (
    ResumeImprovementRequest,
    ResumeImprovementResponse,
    ResumeImprovementSuggestion,
)
from app.modules.resume_matching.engine import canonicalize_skill
from app.modules.skill_extraction.extractor import extract_technical_skills

_WEAK_PHRASES = (
    re.compile(r"\b(worked on|helped with|responsible for|assisted with|involved in)\b", re.I),
)
_METRIC_PATTERN = re.compile(r"\b\d+(?:\.\d+)?%|\b\d+[kKmMxX+]?\b")


class ResumeImprovementEngine:
    """Produces grounded, factual-preserving resume improvement suggestions."""

    def suggest(self, request: ResumeImprovementRequest) -> ResumeImprovementResponse:
        resume_text = request.resume_text.strip()
        extracted_resume_skills = {
            canonical
            for skill in extract_technical_skills({"resume": resume_text})
            if (canonical := canonicalize_skill(skill.name)) is not None
        }
        supplied_resume_skills = {
            canonical
            for name in request.resume_skills
            if (canonical := canonicalize_skill(name)) is not None
        }
        verified_resume_skills = extracted_resume_skills | supplied_resume_skills

        job_skill_names: list[str] = []
        seen_job_canonical: set[str] = set()
        for raw_skill in request.required_skills:
            canonical = canonicalize_skill(raw_skill)
            if canonical and canonical not in seen_job_canonical:
                seen_job_canonical.add(canonical)
                job_skill_names.append(canonical)
        if not job_skill_names and request.job_description.strip():
            for extracted in extract_technical_skills({"job_description": request.job_description}):
                canonical = canonicalize_skill(extracted.name)
                if canonical and canonical not in seen_job_canonical:
                    seen_job_canonical.add(canonical)
                    job_skill_names.append(canonical)

        matched_skills = sorted(s for s in job_skill_names if s in verified_resume_skills)
        unverified_job_skills = sorted(s for s in job_skill_names if s not in verified_resume_skills)

        suggestions: list[ResumeImprovementSuggestion] = []

        # 1. Highlight verified skills that match the target role
        if matched_skills:
            suggestions.append(
                ResumeImprovementSuggestion(
                    category="keyword_alignment",
                    target_section="skills_and_summary",
                    suggestion=(
                        f"Highlight your verified experience with {', '.join(matched_skills)} "
                        "near the top of your resume or skills section."
                    ),
                    rationale=(
                        "These skills appear in both your supplied resume profile and the "
                        "target role requirements."
                    ),
                    grounded_in_facts=matched_skills,
                    requires_candidate_confirmation=False,
                )
            )

        # 2. Rephrase passive/weak bullet phrasing without changing factual scope
        weak_lines = [
            line.strip()
            for line in resume_text.splitlines()
            if any(pattern.search(line) for pattern in _WEAK_PHRASES)
        ]
        if weak_lines:
            suggestions.append(
                ResumeImprovementSuggestion(
                    category="clarity",
                    target_section="experience_or_projects",
                    suggestion=(
                        "Replace passive phrases (such as 'worked on' or 'responsible for') "
                        "with direct action verbs describing what you built, tested, or maintained."
                    ),
                    rationale="Active phrasing improves readability while keeping the exact factual scope.",
                    grounded_in_facts=weak_lines[:3],
                    requires_candidate_confirmation=True,
                )
            )

        # 3. Encourage quantifying existing work if no metrics are detected
        if not _METRIC_PATTERN.search(resume_text):
            suggestions.append(
                ResumeImprovementSuggestion(
                    category="impact",
                    target_section="experience_or_projects",
                    suggestion=(
                        "Where accurate, add measurable outcomes from your actual work "
                        "(for example, latency reduction, test coverage, or request volume)."
                    ),
                    rationale="No quantitative metrics were detected in the supplied resume text.",
                    grounded_in_facts=[],
                    requires_candidate_confirmation=True,
                )
            )

        # 4. Flag unverified job skills separately without fabricating claims
        if unverified_job_skills:
            suggestions.append(
                ResumeImprovementSuggestion(
                    category="section_structure",
                    target_section="skills",
                    suggestion=(
                        f"Only if you have genuine experience with {', '.join(unverified_job_skills)}, "
                        "add concrete project or work bullets demonstrating them; otherwise treat them "
                        "as skill gaps to address."
                    ),
                    rationale=(
                        "These target-role skills were not found in your supplied resume and must "
                        "never be added without real evidence."
                    ),
                    grounded_in_facts=[],
                    requires_candidate_confirmation=True,
                )
            )

        return ResumeImprovementResponse(
            matched_skills=matched_skills,
            unverified_job_skills=unverified_job_skills,
            suggestions=suggestions,
            factual_preservation_checked=True,
        )
