import re
from uuid import UUID

from app.models.resume import (
    PersonalDetailsSection,
    ResumeParseResponse,
    ResumeSection,
    ResumeSectionEntry,
    SkillsSection,
)
from app.modules.resume_parsing.provider import LLMExtractionProvider
from app.modules.skill_extraction.extractor import extract_technical_skills

SECTION_ALIASES = {
    "personal_details": {
        "contact",
        "contact details",
        "contact information",
        "personal details",
        "personal information",
    },
    "education": {
        "academic background",
        "academic qualifications",
        "education",
        "educational background",
        "qualifications",
    },
    "skills": {
        "areas of expertise",
        "core competencies",
        "skills",
        "technical skills",
        "technologies",
    },
    "work_experience": {
        "employment history",
        "experience",
        "professional experience",
        "work experience",
        "work history",
    },
    "projects": {"academic projects", "personal projects", "projects"},
    "achievements": {"achievements", "awards", "honors and awards"},
    "certifications": {"certifications", "certificates", "licenses and certifications"},
}
OTHER_SECTION_ALIASES = {
    "interests",
    "objective",
    "professional summary",
    "publications",
    "summary",
    "volunteer experience",
}


class ResumeParser:
    def __init__(self, provider: LLMExtractionProvider | None = None) -> None:
        self.provider = provider

    async def parse(
        self,
        text: str,
        resume_id: UUID,
        original_filename: str,
        file_type: str,
    ) -> ResumeParseResponse:
        buckets: dict[str, list[ResumeSectionEntry]] = {
            name: [] for name in SECTION_ALIASES
        }
        other_buckets: dict[str, list[ResumeSectionEntry]] = {}
        populated_by_heading: set[str] = set()
        current_section = "personal_details"
        current_other_section: str | None = None

        for line in text.splitlines():
            heading, remainder = _match_heading(line)
            if heading is not None:
                current_other_section = None
                if heading.startswith("other:"):
                    current_other_section = heading.removeprefix("other:")
                    other_buckets.setdefault(current_other_section, [])
                else:
                    current_section = heading
                    populated_by_heading.add(heading)
                if remainder:
                    _append_entry(
                        other_buckets[current_other_section]
                        if current_other_section is not None
                        else buckets[current_section],
                        remainder,
                        source="document_text",
                        confidence=0.95,
                    )
                continue

            entry_confidence = (
                0.95 if current_section in populated_by_heading else 0.75
            )
            if current_other_section is not None:
                _append_entry(other_buckets[current_other_section], line, "document_text", 0.95)
            else:
                _append_entry(
                    buckets[current_section],
                    line,
                    "document_text",
                    entry_confidence,
                )

        if self.provider is not None:
            await self._apply_provider_suggestions(text, buckets)

        section_texts = {
            name: "\n".join(entry.text for entry in entries)
            for name, entries in buckets.items()
        }
        technical_skills = extract_technical_skills(section_texts)
        section_confidences = {
            name: _section_confidence(entries, name, populated_by_heading)
            for name, entries in buckets.items()
        }
        personal_details = _personal_details(
            buckets["personal_details"], section_confidences["personal_details"]
        )
        skills_section = SkillsSection(
            entries=buckets["skills"],
            confidence=section_confidences["skills"],
            technical_skills=technical_skills,
        )
        parsed_sections = {
            name: ResumeSection(
                entries=entries,
                confidence=section_confidences[name],
            )
            for name, entries in buckets.items()
            if name not in {"personal_details", "skills"}
        }
        other_sections = {
            name: ResumeSection(
                entries=entries,
                confidence=_entries_confidence(entries),
            )
            for name, entries in other_buckets.items()
        }
        populated_confidences = [
            section_confidences[name]
            for name, entries in buckets.items()
            if entries
        ]
        overall_confidence = (
            sum(populated_confidences) / len(populated_confidences)
            if populated_confidences
            else 0.0
        )

        return ResumeParseResponse(
            resume_id=resume_id,
            original_filename=original_filename,
            file_type=file_type,
            extraction_confidence=round(overall_confidence, 2),
            personal_details=personal_details,
            education=parsed_sections["education"],
            skills=skills_section,
            work_experience=parsed_sections["work_experience"],
            projects=parsed_sections["projects"],
            achievements=parsed_sections["achievements"],
            certifications=parsed_sections["certifications"],
            other_sections=other_sections,
        )

    async def _apply_provider_suggestions(
        self,
        source_text: str,
        buckets: dict[str, list[ResumeSectionEntry]],
    ) -> None:
        if self.provider is None:
            return
        normalized_source = _normalize_whitespace(source_text).casefold()
        suggestions = await self.provider.suggest_sections(source_text)
        for suggestion in suggestions:
            evidence = _normalize_whitespace(suggestion.evidence)
            if not evidence or evidence.casefold() not in normalized_source:
                continue
            entries = buckets[suggestion.section]
            if any(_normalize_whitespace(entry.text).casefold() == evidence.casefold()
                    for entry in entries):
                continue
            _append_entry(
                entries,
                evidence,
                source="llm_assisted",
                confidence=min(suggestion.confidence, 0.65),
            )


def _match_heading(line: str) -> tuple[str | None, str]:
    cleaned = re.sub(r"^\s*#+\s*", "", line).strip()
    if not cleaned:
        return None, ""
    match = re.match(r"^([^:]{1,60}?)(?:\s*:\s*|\s+-\s+)(.*)$", cleaned)
    candidates = [(cleaned, "")] if match is None else [(match.group(1), match.group(2))]
    for label, remainder in candidates:
        normalized = _normalize_heading(label)
        for section_name, aliases in SECTION_ALIASES.items():
            if normalized in {_normalize_heading(alias) for alias in aliases}:
                return section_name, remainder.strip()
        if normalized in {_normalize_heading(alias) for alias in OTHER_SECTION_ALIASES}:
            return f"other:{normalized}", remainder.strip()
    return None, ""


def _normalize_heading(value: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", value.lower()).strip()


def _append_entry(
    entries: list[ResumeSectionEntry],
    text: str,
    source: str,
    confidence: float,
) -> None:
    cleaned = text.strip()
    if cleaned:
        entries.append(
            ResumeSectionEntry(
                text=cleaned,
                source=source,
                confidence=confidence,
            )
        )


def _entries_confidence(entries: list[ResumeSectionEntry]) -> float:
    if not entries:
        return 0.0
    return round(sum(entry.confidence for entry in entries) / len(entries), 2)


def _section_confidence(
    entries: list[ResumeSectionEntry],
    name: str,
    populated_by_heading: set[str],
) -> float:
    if not entries:
        return 0.0
    confidence = _entries_confidence(entries)
    if name == "personal_details" and name not in populated_by_heading:
        return min(confidence, 0.75)
    return confidence


def _personal_details(
    entries: list[ResumeSectionEntry],
    confidence: float,
) -> PersonalDetailsSection:
    text = "\n".join(entry.text for entry in entries)
    emails = _unique_matches(r"(?i)(?<![\w.+-])[\w.+-]+@[\w-]+(?:\.[\w-]+)+", text)
    phones = []
    for match in re.finditer(r"(?<!\w)\+?[\d().\-\s]{8,}\d(?!\w)", text):
        value = match.group(0).strip()
        digits = re.sub(r"\D", "", value)
        if 10 <= len(digits) <= 15 and value not in phones:
            phones.append(value)
    links = _unique_matches(
        r"(?i)\b(?:https?://|www\.)[^\s<>]+",
        text,
    )
    name = _labeled_value(text, r"(?:full\s+name|name)")
    location = _labeled_value(text, r"(?:location|address)")
    return PersonalDetailsSection(
        entries=entries,
        confidence=confidence,
        name=name,
        emails=emails,
        phone_numbers=phones,
        location=location,
        links=links,
    )


def _unique_matches(pattern: str, text: str) -> list[str]:
    return list(dict.fromkeys(match.group(0).rstrip(".,;)") for match in re.finditer(pattern, text)))


def _labeled_value(text: str, label_pattern: str) -> str | None:
    match = re.search(
        rf"(?im)(?:^|\|)\s*{label_pattern}\s*[:\-]\s*([^|\r\n]+)",
        text,
    )
    if match is None:
        return None
    return match.group(1).split("|", maxsplit=1)[0].strip() or None


def _normalize_whitespace(value: str) -> str:
    return " ".join(value.split())
