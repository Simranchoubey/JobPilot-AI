from collections.abc import Sequence
from typing import Literal, Protocol

from pydantic import BaseModel, Field

ResumeSectionName = Literal[
    "personal_details",
    "education",
    "skills",
    "work_experience",
    "projects",
    "achievements",
    "certifications",
]


class LLMSectionSuggestion(BaseModel):
    section: ResumeSectionName
    evidence: str = Field(min_length=1)
    confidence: float = Field(ge=0.0, le=1.0)


class LLMExtractionProvider(Protocol):
    async def suggest_sections(self, resume_text: str) -> Sequence[LLMSectionSuggestion]:
        """Suggest section labels and quote exact evidence from the supplied resume."""
