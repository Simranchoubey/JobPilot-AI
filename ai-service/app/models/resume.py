from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field


class ResumeSectionEntry(BaseModel):
    text: str
    confidence: float = Field(ge=0.0, le=1.0)
    source: Literal["document_text", "llm_assisted"]


class ResumeSection(BaseModel):
    entries: list[ResumeSectionEntry]
    confidence: float = Field(ge=0.0, le=1.0)


class PersonalDetailsSection(ResumeSection):
    name: str | None = None
    emails: list[str] = Field(default_factory=list)
    phone_numbers: list[str] = Field(default_factory=list)
    location: str | None = None
    links: list[str] = Field(default_factory=list)


class TechnicalSkill(BaseModel):
    name: str
    evidence: str
    source_sections: list[str]
    confidence: float = Field(ge=0.0, le=1.0)


class SkillsSection(ResumeSection):
    technical_skills: list[TechnicalSkill] = Field(default_factory=list)


class ResumeParseResponse(BaseModel):
    resume_id: UUID
    original_filename: str
    file_type: Literal["pdf", "docx"]
    extraction_confidence: float = Field(ge=0.0, le=1.0)
    personal_details: PersonalDetailsSection
    education: ResumeSection
    skills: SkillsSection
    work_experience: ResumeSection
    projects: ResumeSection
    achievements: ResumeSection
    certifications: ResumeSection
    other_sections: dict[str, ResumeSection] = Field(default_factory=dict)
