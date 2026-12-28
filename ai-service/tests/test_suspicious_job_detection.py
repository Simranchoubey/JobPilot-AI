from fastapi.testclient import TestClient
from fastapi import FastAPI

from app.core.security import require_ai_service_token
from app.models.suspicious_job import TextAnalysis, TextConcern
from app.modules.suspicious_job_detection.api import router as suspicious_job_router
from app.modules.suspicious_job_detection.evaluator import SuspiciousJobEvaluator


def test_suspicious_listing_identifies_payment_and_sensitive_information() -> None:
    result = _evaluate(
        "Pay a $250 training fee before your interview. Send your bank account details "
        "and passport number to hiring@gmail.com."
    )

    assert result.risk_level == "HIGH"
    assert result.risk_score >= 50
    assert {signal.code for signal in result.signals} >= {
        "REQUESTS_PAYMENT",
        "REQUESTS_SENSITIVE_INFORMATION",
        "FREE_EMAIL_CONTACT",
    }
    assert any("training fee" in item for item in result.evidence)
    assert "Do not pay" in result.recommended_action


def test_legitimate_job_has_low_score_and_marks_identity_verification_unavailable() -> None:
    result = _evaluate(
        "Northstar is hiring a backend engineer. Apply through "
        "https://careers.northstar.example/jobs/42. The role pays INR 12 LPA."
    )

    assert result.risk_level == "LOW"
    assert result.risk_score == 0
    assert result.signals == []
    assert result.verification_status == "UNAVAILABLE"
    assert "verification was unavailable" in result.recommended_action
    assert result.assessment_timestamp.tzinfo is not None


def test_legitimate_listing_with_fee_and_information_denials_is_not_flagged() -> None:
    result = _evaluate(
        "No application fee is required. We never request bank account details "
        "or charge candidates for interviews."
    )

    assert result.risk_level == "LOW"
    assert result.risk_score == 0
    assert result.signals == []


def test_registration_fee_is_detected_without_explicit_pay_verb() -> None:
    result = _evaluate("A $90 registration fee is required to submit the application.")

    assert result.risk_level == "HIGH"
    assert result.signals[0].code == "REQUESTS_PAYMENT"


def test_domain_mismatch_and_confirmed_repeated_reports_are_explained() -> None:
    result = _evaluate(
        "Apply today for a software engineer position.",
        application_url="https://apply-unknown.example/job/1",
        company_domain="trusted-company.example",
        company_domain_verified=False,
        repeated_suspicious_reports=2,
    )

    assert result.risk_level == "HIGH"
    assert result.verification_status == "NOT_VERIFIED"
    assert {signal.code for signal in result.signals} == {
        "APPLICATION_DOMAIN_MISMATCH",
        "REPEATED_SUSPICIOUS_PATTERN",
    }


def test_shortened_application_link_is_flagged_for_destination_verification() -> None:
    result = _evaluate(
        "Apply through the link below.",
        application_url="https://bit.ly/job-application",
    )

    assert result.risk_level == "MEDIUM"
    assert result.signals[0].code == "SHORTENED_APPLICATION_LINK"


def test_ai_concern_needs_exact_evidence_and_cannot_create_high_risk_alone() -> None:
    class Provider:
        async def analyze_description(self, description):
            return TextAnalysis(concerns=[
                TextConcern(
                    category="MISLEADING_DESCRIPTION",
                    description="The promise may be misleading.",
                    evidence="exceptional income potential",
                ),
                TextConcern(
                    category="PAYMENT_REQUEST",
                    description="Invented evidence.",
                    evidence="send a processing fee",
                ),
            ])

    import asyncio

    result = asyncio.run(SuspiciousJobEvaluator().evaluate(
        _request("This role offers exceptional income potential to first-time applicants."),
        Provider(),
    ))

    assert result.risk_level == "NEEDS_REVIEW"
    assert result.risk_score == 0
    assert len(result.signals) == 1
    assert result.signals[0].source == "AI_ASSISTED"


def test_api_is_protected_and_returns_assessment_timestamp() -> None:
    test_app = FastAPI()
    test_app.include_router(suspicious_job_router)
    test_app.dependency_overrides[require_ai_service_token] = lambda: None
    try:
        response = TestClient(test_app).post("/suspicious-jobs/assess", json={
            "title": "Engineer",
            "company_name": "Example Co",
            "description": "Pay an application fee before the interview.",
        })
    finally:
        test_app.dependency_overrides.clear()

    assert response.status_code == 200
    payload = response.json()
    assert payload["risk_level"] == "HIGH"
    assert payload["assessment_timestamp"]
    assert payload["signals"][0]["evidence"].startswith("Pay an application fee")


def _evaluate(description, **kwargs):
    import asyncio

    return asyncio.run(SuspiciousJobEvaluator().evaluate(_request(description, **kwargs)))


def _request(description, **kwargs):
    from app.models.suspicious_job import SuspiciousJobRequest

    return SuspiciousJobRequest(
        title="Software engineer",
        company_name="Example Co",
        description=description,
        **kwargs,
    )
