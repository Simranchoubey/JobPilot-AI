from fastapi.testclient import TestClient

from app.core.security import require_ai_service_token
from app.main import app
from app.models.skill_gap import SkillGapRequest
from app.modules.skill_gap_analysis.analyzer import SkillGapAnalyzer
from app.modules.skill_gap_analysis.api import get_skill_gap_analyzer


def test_skill_gap_marks_unmentioned_skills_as_unknown_not_absent() -> None:
    result = SkillGapAnalyzer().analyze(SkillGapRequest(
        resume_text="Experience with Python and PostgreSQL.",
        required_skills=["Python", "Java"],
        preferred_skills=["Docker"],
        confirmed_missing_skills=["Java"],
    ))

    assert result.matched_skills == ["Python"]
    assert [(item.name, item.evidence_status) for item in result.missing_skills] == [
        ("Java", "confirmed_absent"),
        ("Docker", "not_mentioned"),
    ]
    assert [item.name for item in result.important_missing_skills] == ["Java"]
    assert [item.name for item in result.optional_skills] == ["Docker"]
    assert "not proof" in result.note


def test_skill_gap_extracts_job_skills_and_preserves_stated_importance() -> None:
    result = SkillGapAnalyzer().analyze(SkillGapRequest(
        resume_skills=["AWS"],
        job_description="Python is required. Docker is nice to have. AWS is preferred.",
    ))

    assert result.matched_skills == ["Amazon Web Services"]
    assert [(item.name, item.importance) for item in result.missing_skills] == [
        ("Docker", "nice_to_have"),
        ("Python", "required"),
    ]
    assert result.suggested_learning_topics
    assert result.project_recommendations


def test_confirmed_absence_conflicting_with_resume_evidence_is_flagged() -> None:
    result = SkillGapAnalyzer().analyze(SkillGapRequest(
        resume_text="Used Kubernetes in a project.",
        required_skills=["Kubernetes"],
        confirmed_missing_skills=["Kubernetes"],
    ))

    assert result.matched_skills == []
    assert result.missing_skills[0].evidence_status == "conflicting_evidence"
    assert result.missing_skills[0].evidence == "Kubernetes"
    assert result.suggested_learning_topics == []
    assert result.project_recommendations == []


def test_optional_or_negated_job_skills_are_not_promoted_to_required() -> None:
    result = SkillGapAnalyzer().analyze(SkillGapRequest(
        job_description="Python is not required. Docker is optional.",
    ))

    assert result.important_missing_skills == []
    assert [(item.name, item.importance) for item in result.optional_skills] == [
        ("Docker", "nice_to_have"),
        ("Python", "preferred"),
    ]


def test_skill_gap_api_requires_internal_token_and_returns_structured_result() -> None:
    app.dependency_overrides[require_ai_service_token] = lambda: None
    app.dependency_overrides[get_skill_gap_analyzer] = SkillGapAnalyzer
    try:
        response = TestClient(app).post("/skill-gaps/analyze", json={
            "resume_text": "Python developer",
            "required_skills": ["Python", "Java"],
        })
    finally:
        app.dependency_overrides.clear()

    assert response.status_code == 200
    assert response.json()["matched_skills"] == ["Python"]
    assert response.json()["missing_skills"][0]["evidence_status"] == "not_mentioned"
