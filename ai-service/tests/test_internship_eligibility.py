from app.models.internship_eligibility import (
    InternshipCandidate,
    InternshipEligibilityRequest,
    InternshipRequirements,
)
from app.core.security import require_ai_service_token
from app.main import app
from app.modules.internship_eligibility.evaluator import InternshipEligibilityChecker
from app.modules.internship_eligibility.requirements import (
    RequirementExtraction,
    extract_explicit_requirements,
    extract_unstructured_requirements,
)
from fastapi.testclient import TestClient


def test_explicit_requirements_are_evaluated_deterministically() -> None:
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(
            graduation_year=2027,
            current_academic_year="YEAR_3",
            degree_level="BACHELORS",
            available_duration_min_months=3,
            available_duration_max_months=6,
            internship_available=True,
            experience_years=1,
            location="Pune, India",
            preferred_work_modes=["HYBRID"],
            skills=["Python", "Postgres"],
        ),
        requirements=InternshipRequirements(
            graduation_year_min=2026,
            graduation_year_max=2028,
            academic_years=["YEAR_3", "YEAR_4"],
            degree_levels=["BACHELORS"],
            duration_min_months=3,
            duration_max_months=6,
            minimum_experience_years=1,
            locations=["Pune"],
            work_modes=["HYBRID"],
            technical_skills=["Python", "PostgreSQL"],
        ),
    )

    result = InternshipEligibilityChecker().evaluate(request, InternshipRequirements())

    assert result.status == "ELIGIBLE"
    assert {reason.status for reason in result.reasons} == {"MET"}


def test_missing_facts_need_verification_and_explicit_failures_reject() -> None:
    checker = InternshipEligibilityChecker()
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(internship_available=True),
        requirements=InternshipRequirements(
            graduation_year_min=2026,
            technical_skills=["Java"],
        ),
    )
    uncertain = checker.evaluate(request, InternshipRequirements())
    assert uncertain.status == "NEEDS_VERIFICATION"
    assert {reason.status for reason in uncertain.reasons} == {"NEEDS_VERIFICATION", "MET"}

    request.candidate.graduation_year = 2024
    rejected = checker.evaluate(request, InternshipRequirements())
    assert rejected.status == "NOT_ELIGIBLE"
    assert any(reason.status == "NOT_MET" for reason in rejected.reasons)


def test_absent_skills_are_not_treated_as_missing_evidence_unless_inventory_is_complete() -> None:
    checker = InternshipEligibilityChecker()
    requirements = InternshipRequirements(technical_skills=["Java"])
    incomplete = InternshipEligibilityRequest(
        candidate=InternshipCandidate(internship_available=True, skills=[]),
        requirements=requirements,
    )
    complete = InternshipEligibilityRequest(
        candidate=InternshipCandidate(
            internship_available=True,
            skills=[],
            skill_inventory_complete=True,
        ),
        requirements=requirements,
    )

    assert checker.evaluate(incomplete, InternshipRequirements()).status == "NEEDS_VERIFICATION"
    assert checker.evaluate(complete, InternshipRequirements()).status == "NOT_ELIGIBLE"


def test_location_and_work_mode_preference_mismatches_need_confirmation() -> None:
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(
            internship_available=True,
            location="Delhi",
            preferred_work_modes=["REMOTE"],
        ),
        requirements=InternshipRequirements(
            locations=["Pune"],
            work_modes=["ONSITE"],
        ),
    )

    result = InternshipEligibilityChecker().evaluate(request, InternshipRequirements())

    assert result.status == "NEEDS_VERIFICATION"
    assert {reason.status for reason in result.reasons} == {"MET", "NEEDS_VERIFICATION"}


def test_resume_conflicting_with_confirmed_missing_skill_requires_review() -> None:
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(
            internship_available=True,
            skills=["Python"],
            confirmed_missing_skills=["Python"],
        ),
        requirements=InternshipRequirements(technical_skills=["Python"]),
    )

    result = InternshipEligibilityChecker().evaluate(request, InternshipRequirements())

    assert result.status == "NEEDS_VERIFICATION"
    assert any("conflicts" in reason.explanation for reason in result.reasons)


def test_unstructured_explicit_requirements_are_extracted_without_ai_deciding() -> None:
    requirements = extract_explicit_requirements(
        "Graduating in 2027, Bachelor's degree required, 3-6 months, at least 1 year experience. "
        "Hybrid internship. Python is required. Docker is nice to have."
    )

    assert requirements.graduation_year_min == requirements.graduation_year_max == 2027
    assert requirements.degree_levels == ["BACHELORS"]
    assert (requirements.duration_min_months, requirements.duration_max_months) == (3, 6)
    assert requirements.minimum_experience_years == 1
    assert requirements.work_modes == ["HYBRID"]
    assert requirements.technical_skills == ["Python"]


def test_unstructured_optional_criteria_do_not_become_disqualifying_rules() -> None:
    requirements = extract_explicit_requirements(
        "Python is not required. Bachelor's degree preferred. "
        "2 years experience is preferred. 6 months is optional."
    )

    assert requirements.technical_skills == []
    assert requirements.degree_levels == []
    assert requirements.minimum_experience_years is None
    assert requirements.duration_min_months is None


def test_no_explicit_job_requirements_never_produces_an_eligible_result() -> None:
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(internship_available=True),
    )

    result = InternshipEligibilityChecker().evaluate(request, InternshipRequirements())

    assert result.status == "NEEDS_VERIFICATION"
    assert result.reasons[-1].criterion == "requirements"


def test_internship_eligibility_api_exposes_detailed_reasons() -> None:
    app.dependency_overrides[require_ai_service_token] = lambda: None
    try:
        response = TestClient(app).post("/internship-eligibility/evaluate", json={
            "candidate": {
                "graduation_year": 2024,
                "internship_available": True,
            },
            "requirements": {"graduation_year_min": 2026},
        })
    finally:
        app.dependency_overrides.clear()

    assert response.status_code == 200
    assert response.json()["status"] == "NOT_ELIGIBLE"
    assert response.json()["reasons"][0]["criterion"] == "graduation year"


def test_optional_ai_extraction_must_quote_source_and_cannot_decide_result() -> None:
    class Provider:
        async def extract_requirements(self, description):
            return RequirementExtraction(
                requirements=InternshipRequirements(
                    graduation_year_min=2026,
                    graduation_year_max=2026,
                ),
                evidence={"graduation_year": "Graduate in 2026"},
            )

    import asyncio

    extracted = asyncio.run(
        extract_unstructured_requirements("Graduate in 2026.", Provider())
    )
    request = InternshipEligibilityRequest(
        candidate=InternshipCandidate(graduation_year=2025, internship_available=True),
        requirements=extracted,
    )
    result = InternshipEligibilityChecker().evaluate(request, InternshipRequirements())

    assert extracted.graduation_year_min == 2026
    assert result.status == "NOT_ELIGIBLE"

    unsupported = asyncio.run(
        extract_unstructured_requirements("No year requirement.", Provider())
    )
    assert unsupported.graduation_year_min is None
