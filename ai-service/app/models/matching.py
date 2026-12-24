from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field, model_validator


class WeightedSkillRequirement(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    importance: Literal["required", "preferred", "nice_to_have"] = "required"
    weight: float | None = Field(default=None, gt=0.0, le=10.0)


class CandidateEligibility(BaseModel):
    experience_years: float | None = Field(default=None, ge=0.0, le=80.0)
    degree_level: str | None = None
    work_authorization: str | None = None


class JobEligibilityRequirements(BaseModel):
    minimum_experience_years: float | None = Field(default=None, ge=0.0, le=80.0)
    required_degree_levels: list[str] = Field(default_factory=list)
    required_work_authorization: str | None = None


class CandidatePreferences(BaseModel):
    desired_roles: list[str] = Field(default_factory=list)
    preferred_locations: list[str] = Field(default_factory=list)
    work_modes: list[str] = Field(default_factory=list)
    employment_types: list[str] = Field(default_factory=list)
    experience_levels: list[str] = Field(default_factory=list)
    minimum_salary: float | None = Field(default=None, ge=0.0)
    salary_currency: str | None = None
    open_to_relocation: bool = False
    excluded_companies: list[str] = Field(default_factory=list)


class JobMatchRequest(BaseModel):
    user_id: UUID
    resume_id: UUID
    job_id: UUID
    resume_text: str = Field(min_length=1, max_length=200_000)
    resume_skills: list[WeightedSkillRequirement]
    job_title: str = Field(min_length=1, max_length=300)
    job_description: str = Field(min_length=1, max_length=100_000)
    required_skills: list[WeightedSkillRequirement] = Field(default_factory=list)
    candidate_eligibility: CandidateEligibility = Field(default_factory=CandidateEligibility)
    job_eligibility: JobEligibilityRequirements = Field(default_factory=JobEligibilityRequirements)
    preferences: CandidatePreferences = Field(default_factory=CandidatePreferences)
    job_location: str | None = None
    job_work_mode: str | None = None
    job_employment_type: str | None = None
    job_experience_level: str | None = None
    job_salary_min: float | None = Field(default=None, ge=0.0)
    job_salary_currency: str | None = None
    job_company: str | None = None


class ComponentScore(BaseModel):
    score: float = Field(ge=0.0, le=100.0)
    weight: float = Field(ge=0.0, le=1.0)
    weighted_points: float = Field(ge=0.0, le=100.0)
    explanation: str


class MatchArea(BaseModel):
    area: str
    score: float = Field(ge=0.0, le=100.0)
    explanation: str


class JobMatchResponse(BaseModel):
    user_id: UUID
    resume_id: UUID
    job_id: UUID
    overall_score: float = Field(ge=0.0, le=100.0)
    skill_score: float = Field(ge=0.0, le=100.0)
    semantic_score: float = Field(ge=0.0, le=100.0)
    eligibility_score: float = Field(ge=0.0, le=100.0)
    preference_score: float = Field(ge=0.0, le=100.0)
    matched_skills: list[str]
    missing_skills: list[str]
    strong_matching_areas: list[MatchArea]
    weak_matching_areas: list[MatchArea]
    eligibility_status: Literal["ELIGIBLE", "INELIGIBLE", "NEEDS_REVIEW"]
    explanation: str
    components: dict[str, ComponentScore]
    calculation_timestamp: datetime
    score_disclaimer: str = (
        "This score compares the supplied resume, job requirements, eligibility, "
        "and preferences. It is not a probability of getting hired."
    )

    @model_validator(mode="after")
    def scores_are_bounded(self) -> "JobMatchResponse":
        values = (
            self.skill_score,
            self.semantic_score,
            self.eligibility_score,
            self.preference_score,
        )
        if any(value < 0 or value > 100 for value in values):
            raise ValueError("Every match component must be between 0 and 100.")
        return self
