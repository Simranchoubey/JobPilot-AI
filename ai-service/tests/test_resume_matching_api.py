from collections.abc import Iterator
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient

from app.core.security import require_ai_service_token
from app.models.matching import (
    CandidateEligibility,
    CandidatePreferences,
    JobEligibilityRequirements,
    JobMatchRequest,
    WeightedSkillRequirement,
)
from app.main import app
from app.modules.resume_matching.api import get_match_store, get_matching_engine
from app.modules.resume_matching.engine import ResumeMatchingEngine


@pytest.fixture(autouse=True)
def reset_dependency_overrides() -> Iterator[None]:
    app.dependency_overrides.clear()
    yield
    app.dependency_overrides.clear()


def test_match_endpoint_calculates_and_persists_explanation() -> None:
    request = JobMatchRequest(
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
    engine = ResumeMatchingEngine(FixedEmbeddingProvider())
    store = RecordingMatchStore()
    app.dependency_overrides[require_ai_service_token] = lambda: None
    app.dependency_overrides[get_matching_engine] = lambda: engine
    app.dependency_overrides[get_match_store] = lambda: store

    response = TestClient(app).post("/matches", json=request.model_dump(mode="json"))

    assert response.status_code == 200
    result = response.json()
    assert result["overall_score"] == pytest.approx(56.0)
    assert result["components"]["semantic"]["weight"] == 0.35
    assert result["eligibility_status"] == "INELIGIBLE"
    assert result["matched_skills"] == ["Java", "SQL"]
    assert result["calculation_timestamp"]
    assert "not a probability of getting hired" in result["score_disclaimer"]
    assert store.saved is not None
    assert store.saved.overall_score == pytest.approx(56.0)


class RecordingMatchStore:
    def __init__(self) -> None:
        self.saved = None

    def save(self, result, model_version: str) -> None:
        self.saved = result
        assert model_version == "test-fixed-vectors"


class FixedEmbeddingProvider:
    model_name = "test-fixed-vectors"

    def embed(self, texts: list[str]) -> list[list[float]]:
        return [[1.0, 0.0], [0.6, 0.8]]
