import re
from typing import Protocol

from pydantic import BaseModel, Field

from app.models.internship_eligibility import InternshipRequirements
from app.modules.skill_extraction.extractor import extract_technical_skills

_REQUIREMENT_CUE = re.compile(
    r"\b(?:required|mandatory|must(?:\s+have|\s+know|\s+be\s+familiar\s+with)?|"
    r"need(?:s)?\s+to\s+have)\b",
    re.I,
)
_OPTIONAL_CUE = re.compile(
    r"\b(?:optional|preferred|nice\s+to\s+have|bonus|desirable|not\s+required|"
    r"not\s+mandatory|not\s+needed)\b",
    re.I,
)


class RequirementExtraction(BaseModel):
    requirements: InternshipRequirements
    evidence: dict[str, str] = Field(default_factory=dict)


class InternshipRequirementProvider(Protocol):
    async def extract_requirements(self, description: str) -> RequirementExtraction:
        """Return interpreted requirements with exact evidence from the job text."""


async def extract_unstructured_requirements(
    description: str,
    provider: InternshipRequirementProvider | None = None,
) -> InternshipRequirements:
    if provider is not None:
        extraction = await provider.extract_requirements(description)
        return _keep_supported_requirements(extraction, description)
    return extract_explicit_requirements(description)


def _keep_supported_requirements(
    extraction: RequirementExtraction,
    description: str,
) -> InternshipRequirements:
    source = " ".join(description.casefold().split())
    supported: dict[str, object] = {}
    evidence_fields = {
        "graduation_year_min": "graduation_year",
        "graduation_year_max": "graduation_year",
        "academic_years": "academic_years",
        "degree_levels": "degree_levels",
        "duration_min_months": "duration",
        "duration_max_months": "duration",
        "minimum_experience_years": "minimum_experience_years",
        "locations": "locations",
        "work_modes": "work_modes",
        "technical_skills": "technical_skills",
    }
    for field_name, evidence_name in evidence_fields.items():
        value = getattr(extraction.requirements, field_name)
        evidence = extraction.evidence.get(evidence_name, "").strip()
        if _OPTIONAL_CUE.search(evidence):
            continue
        if field_name == "technical_skills" and not _REQUIREMENT_CUE.search(evidence):
            continue
        if value and evidence and " ".join(evidence.casefold().split()) in source:
            supported[field_name] = value
    return InternshipRequirements.model_validate(supported)


def extract_explicit_requirements(description: str) -> InternshipRequirements:
    text = description.strip()
    years = _find_years(text)
    academic_years = _find_academic_years(text)
    degrees = _find_required_degrees(text)
    duration_min, duration_max = _find_duration(text)
    experience = _find_experience(text)
    work_modes = _find_work_modes(text)
    technical_skills = _find_required_skills(text)
    return InternshipRequirements(
        graduation_year_min=min(years) if years else None,
        graduation_year_max=max(years) if years else None,
        academic_years=academic_years,
        degree_levels=degrees,
        duration_min_months=duration_min,
        duration_max_months=duration_max,
        minimum_experience_years=experience,
        work_modes=work_modes,
        technical_skills=technical_skills,
    )


def _find_required_skills(text: str) -> list[str]:
    found: dict[str, str] = {}
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if not _REQUIREMENT_CUE.search(sentence) or _OPTIONAL_CUE.search(sentence):
            continue
        for skill in extract_technical_skills({"job_description": sentence}):
            found.setdefault(skill.name.casefold(), skill.name)
    return list(found.values())


def _find_years(text: str) -> list[int]:
    years: set[int] = set()
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if _OPTIONAL_CUE.search(sentence):
            continue
        years.update(
            int(match.group(1))
            for match in re.finditer(
                r"\b(?:graduate|graduating|graduated|class of)\s+(?:in\s+)?(20\d{2})\b",
                sentence,
                re.I,
            )
        )
    return sorted(years)


def _find_academic_years(text: str) -> list[str]:
    years: set[str] = set()
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if _OPTIONAL_CUE.search(sentence):
            continue
        for match in re.finditer(
            r"\b(1st|2nd|3rd|4th|5th|first|second|third|fourth|fifth)\s+year\b",
            sentence,
            re.I,
        ):
            number = {
                "1st": 1, "first": 1, "2nd": 2, "second": 2, "3rd": 3, "third": 3,
                "4th": 4, "fourth": 4, "5th": 5, "fifth": 5,
            }[match.group(1).lower()]
            years.add(f"YEAR_{number}")
    return sorted(years)


def _find_required_degrees(text: str) -> list[str]:
    patterns = {
        "HIGH_SCHOOL": r"\b(?:high school|secondary school)\b",
        "DIPLOMA": r"\bdiploma\b",
        "BACHELORS": r"\b(?:bachelor'?s?|undergraduate|b\.?tech|b\.?e\.?)\b",
        "MASTERS": r"\b(?:master'?s?|postgraduate|m\.?tech|m\.?e\.?)\b",
        "PHD": r"\b(?:ph\.?d\.?|doctorate)\b",
    }
    degrees: set[str] = set()
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if not _REQUIREMENT_CUE.search(sentence) or _OPTIONAL_CUE.search(sentence):
            continue
        degrees.update(
            degree for degree, pattern in patterns.items()
            if re.search(pattern, sentence, re.I)
        )
    return sorted(degrees)


def _find_duration(text: str) -> tuple[int | None, int | None]:
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if _OPTIONAL_CUE.search(sentence):
            continue
        range_match = re.search(
            r"\b(\d{1,2})\s*(?:-|to)\s*(\d{1,2})\s*months?\b", sentence, re.I
        )
        if range_match:
            return int(range_match.group(1)), int(range_match.group(2))
        minimum = re.search(
            r"\b(?:at least|minimum(?: of)?)\s*(\d{1,2})\s*months?\b",
            sentence,
            re.I,
        )
        if minimum:
            return int(minimum.group(1)), None
    return None, None


def _find_experience(text: str) -> float | None:
    for sentence in re.split(r"(?<=[.!?;])\s+|\n", text):
        if _OPTIONAL_CUE.search(sentence):
            continue
        match = re.search(
            r"\b(\d+(?:\.\d+)?)\+?\s+years?\s+(?:of\s+)?(?:relevant\s+)?experience\b",
            sentence,
            re.I,
        )
        if match:
            return float(match.group(1))
    return None


def _find_work_modes(text: str) -> list[str]:
    modes: list[str] = []
    for mode, pattern in (
        ("REMOTE", r"\bremote\b"),
        ("HYBRID", r"\bhybrid\b"),
        ("ONSITE", r"\b(?:on[- ]?site|in[- ]office)\b"),
    ):
        if re.search(pattern, text, re.I):
            modes.append(mode)
    return modes
