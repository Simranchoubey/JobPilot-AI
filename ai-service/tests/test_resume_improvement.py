from fastapi.testclient import TestClient

from app.core.security import require_ai_service_token
from app.main import app
from app.models.resume_improvement import ResumeImprovementRequest
from app.modules.resume_improvement.engine import ResumeImprovementEngine


def test_resume_improvement_preserves_facts_and_separates_unverified_skills() -> None:
    response = ResumeImprovementEngine().suggest(
        ResumeImprovementRequest(
            resume_text=(
                "Backend Intern at Acme\n"
                "- Worked on Python and PostgreSQL APIs."
            ),
            job_title="Backend Engineer",
            required_skills=["Python", "PostgreSQL", "Kubernetes"],
        )
    )

    assert response.factual_preservation_checked is True
    assert response.matched_skills == ["PostgreSQL", "Python"]
    assert response.unverified_job_skills == ["Kubernetes"]

    categories = {item.category for item in response.suggestions}
    assert "keyword_alignment" in categories
    assert "clarity" in categories
    assert "impact" in categories
    assert "section_structure" in categories

    keyword_suggestion = next(
        item for item in response.suggestions if item.category == "keyword_alignment"
    )
    assert "Kubernetes" not in keyword_suggestion.grounded_in_facts
    assert set(keyword_suggestion.grounded_in_facts) == {"PostgreSQL", "Python"}

    clarity_suggestion = next(
        item for item in response.suggestions if item.category == "clarity"
    )
    assert any("Worked on" in line for line in clarity_suggestion.grounded_in_facts)


def test_resume_improvement_endpoint_requires_service_token() -> None:
    client = TestClient(app)
    unauthenticated = client.post(
        "/resume-improvement/suggest",
        json={"resume_text": "Built Java services."},
    )
    assert unauthenticated.status_code in {401, 503}


def test_resume_improvement_endpoint_returns_structured_suggestions() -> None:
    app.dependency_overrides[require_ai_service_token] = lambda: None
    try:
        client = TestClient(app)
        response = client.post(
            "/resume-improvement/suggest",
            json={
                "resume_text": "Built FastAPI services with Python and reduced latency by 30%.",
                "job_description": "Looking for Python and Docker experience.",
            },
        )
        assert response.status_code == 200
        payload = response.json()
        assert payload["factual_preservation_checked"] is True
        assert payload["matched_skills"] == ["Python"]
        assert payload["unverified_job_skills"] == ["Docker"]
        assert all(item["category"] != "impact" for item in payload["suggestions"])
    finally:
        app.dependency_overrides.clear()
