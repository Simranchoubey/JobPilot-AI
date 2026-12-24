from uuid import uuid4

import pytest

from app.models.matching import (
    CandidateEligibility,
    CandidatePreferences,
    JobEligibilityRequirements,
    JobMatchRequest,
    WeightedSkillRequirement,
)
from app.modules.resume_matching.engine import ResumeMatchingEngine
from app.modules.skill_extraction.extractor import extract_technical_skills


class FixedEmbeddingProvider:
    model_name = "test-fixed-vectors"

    def embed(self, texts: list[str]) -> list[list[float]]:
        return [[1.0, 0.0], [0.6, 0.8]]


def test_match_score_uses_configured_component_weights_and_skill_importance() -> None:
    request = _request()
    engine = ResumeMatchingEngine(FixedEmbeddingProvider())

    response = engine.calculate(request)

    assert response.skill_score == pytest.approx(57.14, abs=0.01)
    assert response.semantic_score == pytest.approx(60.0)
    assert response.eligibility_score == pytest.approx(25.0)
    assert response.preference_score == pytest.approx(100.0)
    assert response.overall_score == pytest.approx(56.0)
    assert response.matched_skills == ["Java", "SQL"]
    assert response.missing_skills == ["Python"]
    assert response.eligibility_status == "INELIGIBLE"
    assert "35%" in response.explanation
    assert "probability of getting hired" in response.score_disclaimer


def test_unknown_eligibility_facts_are_review_not_an_invented_mismatch() -> None:
    request = _request()
    request.candidate_eligibility = CandidateEligibility()
    request.job_eligibility = JobEligibilityRequirements(
        minimum_experience_years=5,
        required_degree_levels=["MASTERS"],
    )

    response = ResumeMatchingEngine(FixedEmbeddingProvider()).calculate(request)

    assert response.eligibility_score == 50.0
    assert response.eligibility_status == "NEEDS_REVIEW"


def test_preference_mismatch_reduces_score_and_excluded_company_fails() -> None:
    request = _request()
    request.preferences = CandidatePreferences(
        work_modes=["ONSITE"],
        excluded_companies=["Example Co"],
    )

    response = ResumeMatchingEngine(FixedEmbeddingProvider()).calculate(request)

    assert response.preference_score == 0.0
    assert any(area.area == "Preference" for area in response.weak_matching_areas)


def test_missing_job_skill_list_uses_exact_skills_from_supplied_job_text() -> None:
    request = _request()
    request.required_skills = []
    request.job_description = "Required: Python, AWS, Kubernetes."
    request.resume_skills = [WeightedSkillRequirement(name="Amazon Web Services")]
    request.resume_text = "Worked with AWS."

    response = ResumeMatchingEngine(FixedEmbeddingProvider()).calculate(request)

    assert response.matched_skills == ["Amazon Web Services"]
    assert response.missing_skills == ["Kubernetes", "Python"]
    assert response.skill_score == pytest.approx(33.33, abs=0.01)


def test_skill_dictionary_does_not_match_c_or_java_inside_larger_words() -> None:
    skills = extract_technical_skills({
        "job": "Experienced in C++, C#, JavaScript and Java. Familiar with JavaScripted workflows."
    })

    names = {skill.name for skill in skills}
    assert {"C++", "C#", "JavaScript", "Java"} <= names
    assert "C" not in names


def test_invalid_weights_are_rejected() -> None:
    with pytest.raises(ValueError, match="sum to 1"):
        ResumeMatchingEngine(
            FixedEmbeddingProvider(),
            {"skill": 0.4, "semantic": 0.4, "eligibility": 0.2, "preference": 0.2},
        )


def _request() -> JobMatchRequest:
    return JobMatchRequest(
        user_id=uuid4(),
        resume_id=uuid4(),
        job_id=uuid4(),
        resume_text="Backend engineer with Java and SQL experience.",
        resume_skills=[
            WeightedSkillRequirement(name="java"),
            WeightedSkillRequirement(name="SQL"),
        ],
        job_title="Backend Engineer",
        job_description="Build backend services with Java, Python and SQL.",
        required_skills=[
            WeightedSkillRequirement(name="Java", importance="required"),
            WeightedSkillRequirement(name="Python", importance="required"),
            WeightedSkillRequirement(name="SQL", importance="nice_to_have"),
        ],
        candidate_eligibility=CandidateEligibility(
            experience_years=3,
            degree_level=None,
        ),
        job_eligibility=JobEligibilityRequirements(
            minimum_experience_years=5,
            required_degree_levels=["BACHELORS"],
        ),
        preferences=CandidatePreferences(work_modes=["REMOTE"]),
        job_work_mode="REMOTE",
        job_company="Example Co",
    )
