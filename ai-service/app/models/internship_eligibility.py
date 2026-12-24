from typing import Literal

from pydantic import BaseModel, Field

EligibilityStatus = Literal["ELIGIBLE", "NOT_ELIGIBLE", "NEEDS_VERIFICATION"]
CheckStatus = Literal["MET", "NOT_MET", "NEEDS_VERIFICATION"]
AcademicYear = Literal["YEAR_1", "YEAR_2", "YEAR_3", "YEAR_4", "YEAR_5", "GRADUATED", "OTHER"]


class InternshipCandidate(BaseModel):
    graduation_year: int | None = Field(default=None, ge=1950, le=2100)
    current_academic_year: AcademicYear | None = None
    degree_level: str | None = None
    available_duration_min_months: int | None = Field(default=None, ge=1, le=24)
    available_duration_max_months: int | None = Field(default=None, ge=1, le=24)
    internship_available: bool | None = None
    experience_years: float | None = Field(default=None, ge=0, le=80)
    location: str | None = Field(default=None, max_length=250)
    preferred_work_modes: list[str] = Field(default_factory=list, max_length=10)
    open_to_relocation: bool = False
    skills: list[str] = Field(default_factory=list, max_length=300)
    confirmed_missing_skills: list[str] = Field(default_factory=list, max_length=300)
    skill_inventory_complete: bool = False
    resume_text: str = Field(default="", max_length=200_000)


class InternshipRequirements(BaseModel):
    graduation_year_min: int | None = Field(default=None, ge=1950, le=2100)
    graduation_year_max: int | None = Field(default=None, ge=1950, le=2100)
    academic_years: list[AcademicYear] = Field(default_factory=list, max_length=7)
    degree_levels: list[str] = Field(default_factory=list, max_length=10)
    duration_min_months: int | None = Field(default=None, ge=1, le=24)
    duration_max_months: int | None = Field(default=None, ge=1, le=24)
    minimum_experience_years: float | None = Field(default=None, ge=0, le=80)
    locations: list[str] = Field(default_factory=list, max_length=20)
    work_modes: list[str] = Field(default_factory=list, max_length=5)
    technical_skills: list[str] = Field(default_factory=list, max_length=100)


class InternshipEligibilityRequest(BaseModel):
    candidate: InternshipCandidate
    requirements: InternshipRequirements = Field(default_factory=InternshipRequirements)
    job_description: str = Field(default="", max_length=100_000)


class EligibilityReason(BaseModel):
    criterion: str
    status: CheckStatus
    explanation: str
    evidence: str | None = None


class InternshipEligibilityResponse(BaseModel):
    status: EligibilityStatus
    reasons: list[EligibilityReason]
    extracted_requirements: InternshipRequirements
    explanation: str
