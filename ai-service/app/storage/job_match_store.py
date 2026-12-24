import logging
from typing import Any
from uuid import UUID

import psycopg
from psycopg.rows import dict_row
from psycopg.types.json import Jsonb

from app.models.matching import (
    CandidateEligibility,
    CandidatePreferences,
    JobEligibilityRequirements,
    JobMatchRequest,
    JobMatchResponse,
    WeightedSkillRequirement,
)

logger = logging.getLogger(__name__)


class JobMatchStore:
    def __init__(self, database_url: str) -> None:
        if not database_url:
            raise ValueError("AI_DATABASE_URL is required for PostgreSQL match storage.")
        self.database_url = (
            database_url.removeprefix("jdbc:")
            if database_url.startswith("jdbc:postgresql:")
            else database_url
        )

    def save(self, result: JobMatchResponse, model_version: str) -> None:
        breakdown = {
            "matchedSkills": result.matched_skills,
            "missingSkills": result.missing_skills,
            "strongMatchingAreas": [
                area.model_dump(mode="json") for area in result.strong_matching_areas
            ],
            "weakMatchingAreas": [
                area.model_dump(mode="json") for area in result.weak_matching_areas
            ],
            "components": {
                name: value.model_dump(mode="json")
                for name, value in result.components.items()
            },
            "explanation": result.explanation,
            "scoreDisclaimer": result.score_disclaimer,
        }
        with psycopg.connect(self.database_url) as connection:
            connection.execute(
                """
                INSERT INTO job_matches (
                    user_id, resume_id, job_id, overall_score, semantic_score,
                    skill_score, eligibility_score, preference_score, eligibility_status,
                    score_breakdown, model_version, computed_at
                ) VALUES (
                    %(user_id)s, %(resume_id)s, %(job_id)s, %(overall_score)s,
                    %(semantic_score)s, %(skill_score)s, %(eligibility_score)s,
                    %(preference_score)s, %(eligibility_status)s, %(score_breakdown)s,
                    %(model_version)s, %(computed_at)s
                )
                ON CONFLICT (user_id, resume_id, job_id) DO UPDATE SET
                    overall_score = EXCLUDED.overall_score,
                    semantic_score = EXCLUDED.semantic_score,
                    skill_score = EXCLUDED.skill_score,
                    eligibility_score = EXCLUDED.eligibility_score,
                    preference_score = EXCLUDED.preference_score,
                    eligibility_status = EXCLUDED.eligibility_status,
                    recompute_pending = FALSE,
                    score_breakdown = EXCLUDED.score_breakdown,
                    model_version = EXCLUDED.model_version,
                    computed_at = EXCLUDED.computed_at
                """,
                {
                    "user_id": result.user_id,
                    "resume_id": result.resume_id,
                    "job_id": result.job_id,
                    "overall_score": result.overall_score,
                    "semantic_score": result.semantic_score,
                    "skill_score": result.skill_score,
                    "eligibility_score": result.eligibility_score,
                    "preference_score": result.preference_score,
                    "eligibility_status": result.eligibility_status,
                    "score_breakdown": Jsonb(breakdown),
                    "model_version": model_version,
                    "computed_at": result.calculation_timestamp,
                },
            )

    def get(self, user_id: UUID, resume_id: UUID, job_id: UUID) -> dict[str, Any] | None:
        with psycopg.connect(self.database_url, row_factory=dict_row) as connection:
            return connection.execute(
                """
                SELECT user_id, resume_id, job_id, overall_score, semantic_score,
                       skill_score, eligibility_score, preference_score,
                       eligibility_status, score_breakdown, model_version, computed_at,
                       recompute_pending
                FROM job_matches
                WHERE user_id = %s AND resume_id = %s AND job_id = %s
                  AND eligibility_score IS NOT NULL AND preference_score IS NOT NULL
                """,
                (user_id, resume_id, job_id),
            ).fetchone()

    def claim_pending(self) -> tuple[UUID, UUID, UUID] | None:
        with psycopg.connect(self.database_url) as connection:
            connection.execute(
                """
                UPDATE match_recompute_queue
                SET status = 'PENDING'
                WHERE status = 'PROCESSING'
                  AND updated_at < NOW() - INTERVAL '10 minutes'
                """
            )
            row = connection.execute(
                """
                SELECT user_id, resume_id, job_id
                FROM match_recompute_queue
                WHERE status = 'PENDING'
                ORDER BY queued_at
                FOR UPDATE SKIP LOCKED
                LIMIT 1
                """
            ).fetchone()
            if row is None:
                return None
            user_id, resume_id, job_id = row
            connection.execute(
                """
                UPDATE match_recompute_queue
                SET status = 'PROCESSING', attempts = attempts + 1
                WHERE user_id = %s AND resume_id = %s AND job_id = %s
                """,
                (user_id, resume_id, job_id),
            )
            return user_id, resume_id, job_id

    def load_request(self, user_id: UUID, resume_id: UUID, job_id: UUID) -> JobMatchRequest:
        with psycopg.connect(self.database_url, row_factory=dict_row) as connection:
            row = connection.execute(
                """
                SELECT r.extracted_text, r.parsed_data,
                       j.title, j.description_text, j.location_text, j.work_mode,
                       j.employment_type, j.experience_level, j.salary_min,
                       j.salary_currency, j.company_name, j.min_experience_years,
                       j.metadata,
                       cp.experience_years, cp.degree_level, cp.work_authorization,
                       COALESCE(rs.skill_names, ARRAY[]::text[]) AS resume_skills,
                       COALESCE(cs.skill_names, ARRAY[]::text[]) AS candidate_skills,
                       COALESCE(js.required_skills, '[]'::jsonb) AS required_skills,
                       COALESCE(pref.desired_roles, ARRAY[]::text[]) AS desired_roles,
                       COALESCE(pref.preferred_locations, ARRAY[]::text[]) AS preferred_locations,
                       COALESCE(pref.work_modes, ARRAY[]::text[]) AS work_modes,
                       COALESCE(pref.employment_types, ARRAY[]::text[]) AS employment_types,
                       COALESCE(pref.experience_levels, ARRAY[]::text[]) AS experience_levels,
                       pref.min_salary, pref.salary_currency AS preferred_salary_currency,
                       COALESCE(pref.open_to_relocation, FALSE) AS open_to_relocation,
                       COALESCE(pref.excluded_companies, ARRAY[]::text[]) AS excluded_companies
                FROM resumes r
                JOIN jobs j ON j.id = %s
                LEFT JOIN candidate_profiles cp ON cp.user_id = %s
                LEFT JOIN LATERAL (
                    SELECT ARRAY_AGG(s.name ORDER BY s.name) AS skill_names
                    FROM resume_skills rsk
                    JOIN skills s ON s.id = rsk.skill_id
                    WHERE rsk.resume_id = r.id
                ) rs ON TRUE
                LEFT JOIN LATERAL (
                    SELECT ARRAY_AGG(s.name ORDER BY s.name) AS skill_names
                    FROM candidate_skills csk
                    JOIN skills s ON s.id = csk.skill_id
                    WHERE csk.user_id = %s
                ) cs ON TRUE
                LEFT JOIN LATERAL (
                    SELECT JSONB_AGG(JSONB_BUILD_OBJECT(
                        'name', s.name,
                        'importance', CASE js.requirement_level
                            WHEN 'REQUIRED' THEN 'required'
                            WHEN 'PREFERRED' THEN 'preferred'
                            ELSE 'nice_to_have'
                        END
                    ) ORDER BY s.name) AS required_skills
                    FROM job_skills js
                    JOIN skills s ON s.id = js.skill_id
                    WHERE js.job_id = j.id
                ) js ON TRUE
                LEFT JOIN job_preferences pref ON pref.user_id = %s
                WHERE r.id = %s AND r.user_id = %s AND j.status IN ('ACTIVE', 'NEEDS_REVIEW')
                """,
                (job_id, user_id, user_id, user_id, resume_id, user_id),
            ).fetchone()
        if row is None:
            raise LookupError("The queued resume or job no longer exists or is not owned by the user.")
        resume_text = row["extracted_text"] or _text_from_parsed_data(row["parsed_data"])
        if not resume_text:
            raise ValueError("The queued resume has no extracted text.")
        parsed_skills = row["resume_skills"] or _skills_from_parsed_data(row["parsed_data"])
        parsed_skills = sorted(set(parsed_skills) | set(row["candidate_skills"]))
        metadata = row["metadata"] if isinstance(row["metadata"], dict) else {}
        eligibility_data = metadata.get("eligibilityRequirements", {})
        if not isinstance(eligibility_data, dict):
            eligibility_data = {}

        return JobMatchRequest(
            user_id=user_id,
            resume_id=resume_id,
            job_id=job_id,
            resume_text=resume_text[:200_000],
            resume_skills=[
                WeightedSkillRequirement(name=name, importance="required")
                for name in parsed_skills
            ],
            job_title=row["title"],
            job_description=row["description_text"][:100_000],
            required_skills=[
                WeightedSkillRequirement.model_validate(item)
                for item in (row["required_skills"] or [])
            ],
            candidate_eligibility=CandidateEligibility(
                experience_years=row["experience_years"],
                degree_level=row["degree_level"],
                work_authorization=row["work_authorization"],
            ),
            job_eligibility=JobEligibilityRequirements(
                minimum_experience_years=row["min_experience_years"],
                required_degree_levels=eligibility_data.get("requiredDegreeLevels", []),
                required_work_authorization=eligibility_data.get("workAuthorization"),
            ),
            preferences=CandidatePreferences(
                desired_roles=row["desired_roles"],
                preferred_locations=row["preferred_locations"],
                work_modes=row["work_modes"],
                employment_types=row["employment_types"],
                experience_levels=row["experience_levels"],
                minimum_salary=row["min_salary"],
                salary_currency=row["preferred_salary_currency"],
                open_to_relocation=row["open_to_relocation"],
                excluded_companies=row["excluded_companies"],
            ),
            job_location=row["location_text"],
            job_work_mode=row["work_mode"],
            job_employment_type=row["employment_type"],
            job_experience_level=row["experience_level"],
            job_salary_min=row["salary_min"],
            job_salary_currency=row["salary_currency"],
            job_company=row["company_name"],
        )

    def finish_pending(self, user_id: UUID, resume_id: UUID, job_id: UUID) -> None:
        with psycopg.connect(self.database_url) as connection:
            connection.execute(
                """
                DELETE FROM match_recompute_queue
                WHERE user_id = %s AND resume_id = %s AND job_id = %s
                  AND status = 'PROCESSING'
                """,
                (user_id, resume_id, job_id),
            )

    def retry_pending(
        self,
        user_id: UUID,
        resume_id: UUID,
        job_id: UUID,
        error: str,
    ) -> None:
        with psycopg.connect(self.database_url) as connection:
            connection.execute(
                """
                UPDATE match_recompute_queue
                SET status = CASE WHEN attempts >= 5 THEN 'FAILED' ELSE 'PENDING' END,
                    last_error = %s
                WHERE user_id = %s AND resume_id = %s AND job_id = %s
                """,
                (error[:1000], user_id, resume_id, job_id),
            )


def _text_from_parsed_data(parsed_data: Any) -> str:
    if not isinstance(parsed_data, dict):
        return ""
    values: list[str] = []
    for section_name in (
        "personal_details",
        "education",
        "skills",
        "work_experience",
        "projects",
        "achievements",
        "certifications",
    ):
        section = parsed_data.get(section_name)
        if not isinstance(section, dict):
            continue
        for entry in section.get("entries", []):
            if isinstance(entry, dict) and isinstance(entry.get("text"), str):
                values.append(entry["text"])
    return "\n".join(values)


def _skills_from_parsed_data(parsed_data: Any) -> list[str]:
    if not isinstance(parsed_data, dict):
        return []
    skills = parsed_data.get("skills")
    if not isinstance(skills, dict):
        return []
    return [
        item["name"]
        for item in skills.get("technical_skills", [])
        if isinstance(item, dict) and isinstance(item.get("name"), str)
    ]
