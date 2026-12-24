import re
from collections.abc import Mapping

from app.models.resume import TechnicalSkill

SKILL_ALIASES: dict[str, tuple[str, ...]] = {
    "Amazon Web Services": ("AWS", "Amazon Web Services"),
    "C": ("C",),
    "C#": ("C#", "C Sharp"),
    "C++": ("C++",),
    "Docker": ("Docker",),
    "FastAPI": ("FastAPI",),
    "Git": ("Git",),
    "Go": ("Golang",),
    "Java": ("Java",),
    "JavaScript": ("JavaScript", "JS"),
    "Kubernetes": ("Kubernetes", "K8s"),
    "Microsoft Azure": ("Microsoft Azure", "Azure"),
    "MongoDB": ("MongoDB",),
    "MySQL": ("MySQL",),
    "Node.js": ("Node.js", "NodeJS"),
    "Pandas": ("pandas",),
    "PostgreSQL": ("PostgreSQL", "Postgres"),
    "Python": ("Python",),
    "PyTorch": ("PyTorch",),
    "React": ("React", "React.js"),
    "Redis": ("Redis",),
    "Spring": ("Spring Boot", "Spring"),
    "SQL": ("SQL",),
    "scikit-learn": ("scikit-learn", "sklearn"),
    "TensorFlow": ("TensorFlow",),
    "TypeScript": ("TypeScript", "TS"),
}


def extract_technical_skills(
    section_texts: Mapping[str, str],
) -> list[TechnicalSkill]:
    found: dict[str, tuple[str, set[str]]] = {}
    for section_name, text in section_texts.items():
        for normalized_name, aliases in SKILL_ALIASES.items():
            canonical_name = normalized_name.strip()
            for alias in sorted(aliases, key=len, reverse=True):
                trailing_boundary = (
                    r"(?![\w+#])(?!(?:\s+Sharp\b))"
                    if canonical_name == "C"
                    else r"(?![\w])"
                )
                pattern = re.compile(
                    rf"(?<![\w]){re.escape(alias)}{trailing_boundary}",
                    flags=re.IGNORECASE,
                )
                match = pattern.search(text)
                if match:
                    evidence, sections = found.setdefault(canonical_name, (match.group(0), set()))
                    sections.add(section_name)
                    found[canonical_name] = (evidence, sections)
                    break

    return [
        TechnicalSkill(
            name=name,
            evidence=evidence,
            source_sections=sorted(sections),
            confidence=0.98,
        )
        for name, (evidence, sections) in sorted(found.items())
    ]
