from datetime import datetime
from typing import Literal, Protocol
from urllib.parse import urlparse

from pydantic import BaseModel, Field, field_validator

RiskLevel = Literal["LOW", "MEDIUM", "HIGH", "NEEDS_REVIEW"]
SignalSeverity = Literal["LOW", "MEDIUM", "HIGH"]


class SuspiciousJobRequest(BaseModel):
    title: str = Field(min_length=1, max_length=300)
    company_name: str = Field(min_length=1, max_length=200)
    description: str = Field(default="", max_length=100_000)
    application_url: str | None = Field(default=None, max_length=2_000)
    company_domain: str | None = Field(default=None, max_length=255)
    company_domain_verified: bool | None = None
    repeated_suspicious_reports: int = Field(default=0, ge=0, le=10_000)

    @field_validator("application_url")
    @classmethod
    def validate_application_url(cls, value: str | None) -> str | None:
        if value is None:
            return None
        parsed = urlparse(value)
        if parsed.scheme not in {"http", "https"} or not parsed.hostname:
            raise ValueError("Application URL must be a valid HTTP or HTTPS URL.")
        return value


class SuspiciousJobSignal(BaseModel):
    code: str
    category: str
    severity: SignalSeverity
    description: str
    evidence: str
    source: Literal["RULE", "AI_ASSISTED"]


class SuspiciousJobAssessment(BaseModel):
    risk_score: int = Field(ge=0, le=100)
    risk_level: RiskLevel
    signals: list[SuspiciousJobSignal]
    evidence: list[str]
    recommended_action: str
    verification_status: Literal["VERIFIED", "NOT_VERIFIED", "UNAVAILABLE"]
    assessment_timestamp: datetime


class TextConcern(BaseModel):
    category: Literal[
        "PAYMENT_REQUEST",
        "SENSITIVE_INFORMATION",
        "MISLEADING_DESCRIPTION",
        "INCONSISTENT_INFORMATION",
    ]
    description: str = Field(min_length=1, max_length=500)
    evidence: str = Field(min_length=1, max_length=1_000)


class TextAnalysis(BaseModel):
    concerns: list[TextConcern] = Field(default_factory=list, max_length=10)


class SuspiciousJobTextProvider(Protocol):
    async def analyze_description(self, description: str) -> TextAnalysis:
        ...
