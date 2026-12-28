from typing import Literal

from pydantic import BaseModel, Field

SuggestionCategory = Literal[
    "clarity",
    "impact",
    "keyword_alignment",
    "section_structure",
]


class ResumeImprovementRequest(BaseModel):
    resume_text: str = Field(min_length=1, max_length=200_000)
    resume_skills: list[str] = Field(default_factory=list, max_length=300)
    job_title: str = Field(default="", max_length=200)
    job_description: str = Field(default="", max_length=100_000)
    required_skills: list[str] = Field(default_factory=list, max_length=200)


class ResumeImprovementSuggestion(BaseModel):
    category: SuggestionCategory
    target_section: str
    suggestion: str
    rationale: str
    grounded_in_facts: list[str] = Field(default_factory=list)
    requires_candidate_confirmation: bool = False


class ResumeImprovementResponse(BaseModel):
    matched_skills: list[str]
    unverified_job_skills: list[str]
    suggestions: list[ResumeImprovementSuggestion]
    factual_preservation_checked: bool = True
    policy_note: str = (
        "Suggestions only rephrase, structure, or highlight skills and experience "
        "explicitly present in the supplied resume. Unmentioned job skills are listed "
        "separately and are never added as candidate claims."
    )
