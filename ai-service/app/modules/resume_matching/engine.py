import math
import re
from datetime import datetime, timezone
from collections.abc import Mapping, Sequence

from app.core.config import Settings
from app.models.matching import (
    CandidateEligibility,
    ComponentScore,
    JobEligibilityRequirements,
    JobMatchRequest,
    JobMatchResponse,
    MatchArea,
    WeightedSkillRequirement,
)
from app.modules.embedding_generation.provider import SentenceEmbeddingProvider
from app.modules.skill_extraction.extractor import SKILL_ALIASES, extract_technical_skills

DEFAULT_IMPORTANCE_WEIGHTS = {
    "required": 3.0,
    "preferred": 2.0,
    "nice_to_have": 1.0,
}


class ResumeMatchingEngine:
    def __init__(
        self,
        embedding_provider: SentenceEmbeddingProvider,
        weights: Mapping[str, float] | None = None,
    ) -> None:
        self.embedding_provider = embedding_provider
        self.weights = dict(weights or {
            "skill": 0.35,
            "semantic": 0.35,
            "eligibility": 0.20,
            "preference": 0.10,
        })
        if set(self.weights) != {"skill", "semantic", "eligibility", "preference"}:
            raise ValueError("Match weights must define the four supported score components.")
        if any(weight < 0 for weight in self.weights.values()) or not math.isclose(
            sum(self.weights.values()), 1.0, abs_tol=1e-9
        ):
            raise ValueError("Match component weights must be non-negative and sum to 1.")

    def calculate(self, request: JobMatchRequest) -> JobMatchResponse:
        job_requirements = _merge_requirements(
            request.required_skills
            or [
                WeightedSkillRequirement(name=skill.name)
                for skill in extract_technical_skills(
                    {"job_description": request.job_description}
                )
            ]
        )
        candidate_skills = request.resume_skills or [
            WeightedSkillRequirement(name=skill.name)
            for skill in extract_technical_skills({"resume": request.resume_text})
        ]
        resume_skill_names = {
            canonical for item in candidate_skills
            if (canonical := canonicalize_skill(item.name)) is not None
        }
        matched = sorted(
            requirement.name
            for requirement in job_requirements
            if canonicalize_skill(requirement.name) in resume_skill_names
        )
        missing = sorted(
            requirement.name
            for requirement in job_requirements
            if canonicalize_skill(requirement.name) not in resume_skill_names
        )
        skill_score, skill_explanation = _skill_score(
            job_requirements, resume_skill_names
        )
        semantic_score = _semantic_score(
            self.embedding_provider,
            request.resume_text,
            f"{request.job_title}\n{request.job_description}",
        )
        eligibility_score, eligibility_status, eligibility_explanation = _eligibility_score(
            request.candidate_eligibility,
            request.job_eligibility,
        )
        preference_score, preference_explanation = _preference_score(request)

        values = {
            "skill": (skill_score, skill_explanation),
            "semantic": (
                semantic_score,
                "Cosine similarity between local sentence embeddings for the resume and job text.",
            ),
            "eligibility": (eligibility_score, eligibility_explanation),
            "preference": (preference_score, preference_explanation),
        }
        components = {
            name: ComponentScore(
                score=round(score, 2),
                weight=self.weights[name],
                weighted_points=round(score * self.weights[name], 2),
                explanation=explanation,
            )
            for name, (score, explanation) in values.items()
        }
        overall_score = round(
            sum(component.weighted_points for component in components.values()),
            2,
        )
        areas = [
            MatchArea(area=name.replace("_", " ").title(), score=round(score, 2),
                      explanation=explanation)
            for name, (score, explanation) in values.items()
        ]
        explanation = (
            f"Overall score {overall_score:.2f}/100 = "
            + " + ".join(
                f"{components[name].score:.2f} × {components[name].weight:.0%} "
                f"({components[name].weighted_points:.2f})"
                for name in ("skill", "semantic", "eligibility", "preference")
            )
            + ". Scores compare the supplied information and do not estimate hiring odds."
        )
        return JobMatchResponse(
            user_id=request.user_id,
            resume_id=request.resume_id,
            job_id=request.job_id,
            overall_score=overall_score,
            skill_score=round(skill_score, 2),
            semantic_score=round(semantic_score, 2),
            eligibility_score=round(eligibility_score, 2),
            preference_score=round(preference_score, 2),
            matched_skills=matched,
            missing_skills=missing,
            strong_matching_areas=[area for area in areas if area.score >= 75],
            weak_matching_areas=[area for area in areas if area.score < 50],
            eligibility_status=eligibility_status,
            explanation=explanation,
            components=components,
            calculation_timestamp=datetime.now(timezone.utc),
        )


def weights_from_settings(settings: Settings) -> dict[str, float]:
    return {
        "skill": settings.match_skill_weight,
        "semantic": settings.match_semantic_weight,
        "eligibility": settings.match_eligibility_weight,
        "preference": settings.match_preference_weight,
    }


def canonicalize_skill(value: str) -> str | None:
    normalized = _normalize(value)
    if not normalized:
        return None
    for canonical, aliases in SKILL_ALIASES.items():
        if normalized == _normalize(canonical) or any(
            normalized == _normalize(alias) for alias in aliases
        ):
            return canonical.strip()
    return normalized


def _merge_requirements(
    requirements: Sequence[WeightedSkillRequirement],
) -> list[WeightedSkillRequirement]:
    merged: dict[str, WeightedSkillRequirement] = {}
    for requirement in requirements:
        canonical = canonicalize_skill(requirement.name)
        if canonical is None:
            continue
        current = merged.get(canonical)
        incoming_weight = _importance_weight(requirement)
        if current is None or incoming_weight > _importance_weight(current):
            merged[canonical] = requirement.model_copy(update={"name": canonical})
    return list(merged.values())


def _importance_weight(requirement: WeightedSkillRequirement) -> float:
    if requirement.weight is not None:
        return requirement.weight
    return DEFAULT_IMPORTANCE_WEIGHTS[requirement.importance]


def _skill_score(
    requirements: Sequence[WeightedSkillRequirement],
    candidate_skills: set[str],
) -> tuple[float, str]:
    if not requirements:
        return 100.0, "No job skill requirements were supplied, so skill fit is neutral."
    total_weight = sum(_importance_weight(item) for item in requirements)
    earned_weight = sum(
        _importance_weight(item)
        for item in requirements
        if canonicalize_skill(item.name) in candidate_skills
    )
    score = 100.0 * earned_weight / total_weight
    return score, (
        f"Matched skill importance weight {earned_weight:g} of {total_weight:g}; "
        "required skills count more than preferred and nice-to-have skills."
    )


def _semantic_score(
    provider: SentenceEmbeddingProvider,
    resume_text: str,
    job_text: str,
) -> float:
    vectors = provider.embed([resume_text, job_text])
    if len(vectors) != 2 or not vectors[0] or len(vectors[0]) != len(vectors[1]):
        raise ValueError("Embedding provider returned vectors with an invalid shape.")
    left_norm = math.sqrt(sum(value * value for value in vectors[0]))
    right_norm = math.sqrt(sum(value * value for value in vectors[1]))
    if left_norm == 0 or right_norm == 0:
        raise ValueError("Embedding provider returned a zero-length sentence vector.")
    cosine = sum(left * right for left, right in zip(vectors[0], vectors[1], strict=True)) / (
        left_norm * right_norm
    )
    return min(100.0, max(0.0, cosine * 100.0))


def _eligibility_score(
    candidate: CandidateEligibility,
    requirements: JobEligibilityRequirements,
) -> tuple[float, str, str]:
    checks: list[tuple[bool | None, str]] = []
    if requirements.minimum_experience_years is not None:
        outcome = (
            None if candidate.experience_years is None
            else candidate.experience_years >= requirements.minimum_experience_years
        )
        checks.append((outcome, "minimum experience"))
    if requirements.required_degree_levels:
        outcome = (
            None if candidate.degree_level is None
            else _normalize(candidate.degree_level)
            in {_normalize(value) for value in requirements.required_degree_levels}
        )
        checks.append((outcome, "required degree"))
    if requirements.required_work_authorization:
        outcome = (
            None if candidate.work_authorization is None
            else _normalize(candidate.work_authorization)
            == _normalize(requirements.required_work_authorization)
        )
        checks.append((outcome, "work authorization"))

    if not checks:
        return 100.0, "ELIGIBLE", "No explicit eligibility requirements were supplied."
    earned = sum(50.0 if result is None else 100.0 if result else 0.0 for result, _ in checks)
    score = earned / len(checks)
    failed = [label for result, label in checks if result is False]
    unknown = [label for result, label in checks if result is None]
    if failed:
        status = "INELIGIBLE"
    elif unknown:
        status = "NEEDS_REVIEW"
    else:
        status = "ELIGIBLE"
    details = []
    if failed:
        details.append("known mismatches: " + ", ".join(failed))
    if unknown:
        details.append("not provided: " + ", ".join(unknown))
    if not details:
        details.append("all supplied requirements are met")
    return score, status, "Eligibility checks: " + "; ".join(details) + "."


def _preference_score(request: JobMatchRequest) -> tuple[float, str]:
    preference = request.preferences
    checks: list[tuple[float, str]] = []
    if preference.desired_roles:
        checks.append((
            _match_text(request.job_title, preference.desired_roles),
            "desired role",
        ))
    if preference.preferred_locations:
        location_score = (
            100.0 if preference.open_to_relocation
            else _match_text(request.job_location, preference.preferred_locations)
        )
        checks.append((location_score, "preferred location"))
    if preference.work_modes:
        checks.append((
            _match_choice(request.job_work_mode, preference.work_modes),
            "work mode",
        ))
    if preference.employment_types:
        checks.append((
            _match_choice(request.job_employment_type, preference.employment_types),
            "employment type",
        ))
    if preference.experience_levels:
        checks.append((
            _match_choice(request.job_experience_level, preference.experience_levels),
            "experience level",
        ))
    if preference.minimum_salary is not None:
        salary_score = (
            50.0 if request.job_salary_min is None
            else 50.0 if preference.salary_currency and request.job_salary_currency is None
            else 0.0 if preference.salary_currency and request.job_salary_currency
            and _normalize(preference.salary_currency) != _normalize(request.job_salary_currency)
            else 100.0 if request.job_salary_min >= preference.minimum_salary
            else 0.0
        )
        checks.append((salary_score, "minimum salary"))
    if preference.excluded_companies:
        company_score = (
            0.0 if request.job_company and any(
                _normalize(request.job_company) == _normalize(company)
                for company in preference.excluded_companies
            )
            else 50.0 if request.job_company is None
            else 100.0
        )
        checks.append((company_score, "excluded companies"))

    if not checks:
        return 100.0, "No candidate preferences were supplied."
    score = sum(result for result, _ in checks) / len(checks)
    details = ", ".join(
        f"{label} {result:.0f}/100" for result, label in checks
    )
    return score, "Preference checks: " + details + "."


def _match_choice(actual: str | None, preferred: Sequence[str]) -> float:
    if actual is None:
        return 50.0
    return 100.0 if _normalize(actual) in {_normalize(item) for item in preferred} else 0.0


def _match_text(actual: str | None, preferred: Sequence[str]) -> float:
    if actual is None:
        return 50.0
    normalized_actual = _normalize(actual)
    if any(_normalize(item) in normalized_actual for item in preferred):
        return 100.0
    return 0.0


def _normalize(value: str) -> str:
    return re.sub(r"[^a-z0-9+#.]+", " ", value.casefold()).strip()
