from typing import Literal

from pydantic import BaseModel, Field

SkillImportance = Literal["required", "preferred", "nice_to_have", "unspecified"]
SkillEvidenceStatus = Literal[
    "matched",
    "confirmed_absent",
    "not_mentioned",
    "conflicting_evidence",
]


class SkillRequirement(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    importance: SkillImportance = "unspecified"


class SkillGapRequest(BaseModel):
    resume_text: str = Field(default="", max_length=200_000)
    resume_skills: list[str] = Field(default_factory=list, max_length=300)
    confirmed_missing_skills: list[str] = Field(default_factory=list, max_length=300)
    required_skills: list[str] = Field(default_factory=list, max_length=200)
    preferred_skills: list[str] = Field(default_factory=list, max_length=200)
    optional_skills: list[str] = Field(default_factory=list, max_length=200)
    job_description: str = Field(default="", max_length=100_000)


class SkillGapItem(BaseModel):
    name: str
    importance: SkillImportance
    evidence_status: SkillEvidenceStatus
    evidence: str | None = None


class SkillGapResponse(BaseModel):
    matched_skills: list[str]
    missing_skills: list[SkillGapItem]
    important_missing_skills: list[SkillGapItem]
    optional_skills: list[SkillGapItem]
    suggested_learning_topics: list[str]
    project_recommendations: list[str]
    note: str = (
        "A skill not mentioned in the supplied resume is not proof that the candidate "
        "lacks it. Only explicitly confirmed missing skills are marked confirmed_absent. "
        "Conflicting resume evidence is flagged for review."
    )
