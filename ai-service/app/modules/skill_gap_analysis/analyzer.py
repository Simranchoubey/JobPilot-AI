import re
from collections.abc import Sequence

from app.models.skill_gap import (
    SkillEvidenceStatus,
    SkillGapItem,
    SkillGapRequest,
    SkillGapResponse,
    SkillImportance,
    SkillRequirement,
)
from app.modules.resume_matching.engine import canonicalize_skill
from app.modules.skill_extraction.extractor import extract_technical_skills

_GUIDANCE: dict[str, tuple[str, str]] = {
    "Amazon Web Services": ("AWS fundamentals, IAM, networking, and core compute services",
                            "Deploy a small API with infrastructure-as-code and least-privilege IAM"),
    "Docker": ("Images, containers, volumes, and multi-stage builds",
               "Containerize a small API and add a reproducible local development setup"),
    "FastAPI": ("Pydantic validation, dependency injection, and asynchronous routes",
                "Build a typed API with validation, persistence, and automated tests"),
    "Java": ("Core Java, collections, concurrency, and JVM debugging",
             "Build a small service with input validation and a focused test suite"),
    "JavaScript": ("Modern JavaScript, browser APIs, and asynchronous programming",
                   "Build an accessible client-side tool that consumes a public API"),
    "Kubernetes": ("Deployments, services, probes, configuration, and resource limits",
                   "Deploy a containerized API with health probes and a rolling update"),
    "Microsoft Azure": ("Azure identity, networking, compute, and monitoring fundamentals",
                        "Deploy a small service with managed identity and application monitoring"),
    "PostgreSQL": ("Relational modeling, joins, indexes, and query plans",
                   "Model a small application database and compare indexed query plans"),
    "Python": ("Python data structures, packaging, typing, and automated testing",
               "Build a tested command-line tool or API around a small real dataset"),
    "React": ("Components, state, forms, accessibility, and data fetching",
              "Build a responsive form-driven interface with loading and error states"),
    "Spring": ("Spring dependency injection, REST controllers, validation, and testing",
               "Build a small Spring Boot API with validation and repository tests"),
    "SQL": ("Filtering, joins, aggregation, and relational query design",
            "Create a small relational dataset and answer practical questions with SQL"),
    "TypeScript": ("Type narrowing, generics, and modeling API responses",
                   "Build a typed client for a small REST API with validation and tests"),
}
_REQUIRED_CUE = re.compile(r"\b(?:required|must\s+have|must\s+know|mandatory)\b", re.I)
_OPTIONAL_CUE = re.compile(
    r"\b(?:preferred|nice\s+to\s+have|bonus|optional|not\s+required|"
    r"not\s+mandatory|not\s+needed)\b",
    re.I,
)


class SkillGapAnalyzer:
    def analyze(self, request: SkillGapRequest) -> SkillGapResponse:
        resume_text = request.resume_text.strip()
        detected = extract_technical_skills({"resume": resume_text})
        evidence_by_skill = {
            _canonical(skill.name): skill.evidence for skill in detected
        }
        for skill in request.resume_skills:
            canonical = _canonical(skill)
            if canonical:
                evidence_by_skill.setdefault(canonical, "Listed in candidate-provided resume skills.")

        confirmed_absent = {_canonical(skill) for skill in request.confirmed_missing_skills}
        confirmed_absent.discard(None)
        requirements = _requirements(request)

        matched: list[str] = []
        missing: list[SkillGapItem] = []
        optional: list[SkillGapItem] = []
        for requirement in requirements:
            canonical = _canonical(requirement.name)
            if canonical is None:
                continue
            evidence = evidence_by_skill.get(canonical)
            if canonical in confirmed_absent:
                status: SkillEvidenceStatus = (
                    "conflicting_evidence" if evidence else "confirmed_absent"
                )
                item = SkillGapItem(
                    name=canonical,
                    importance=requirement.importance,
                    evidence_status=status,
                    evidence=evidence,
                )
                missing.append(item)
            elif evidence:
                matched.append(canonical)
                item = SkillGapItem(
                    name=canonical,
                    importance=requirement.importance,
                    evidence_status="matched",
                    evidence=evidence,
                )
            else:
                item = SkillGapItem(
                    name=canonical,
                    importance=requirement.importance,
                    evidence_status="not_mentioned",
                )
                missing.append(item)
            if requirement.importance != "required":
                optional.append(item)
        important_missing = [
            item for item in missing
            if item.importance == "required"
        ]
        topics: list[str] = []
        projects: list[str] = []
        for item in missing:
            if item.evidence_status == "conflicting_evidence":
                continue
            topic, project = _GUIDANCE.get(
                item.name,
                (
                    f"Learn the core concepts and common workflows for {item.name}.",
                    f"Build a small, tested project that uses {item.name} for a clear purpose.",
                ),
            )
            _append_unique(topics, topic)
            _append_unique(projects, project)

        return SkillGapResponse(
            matched_skills=sorted(set(matched)),
            missing_skills=missing,
            important_missing_skills=important_missing,
            optional_skills=optional,
            suggested_learning_topics=topics,
            project_recommendations=projects,
        )


def _requirements(request: SkillGapRequest) -> list[SkillRequirement]:
    requirements: dict[str, SkillRequirement] = {}
    for importance, names in (
        ("required", request.required_skills),
        ("preferred", request.preferred_skills),
        ("nice_to_have", request.optional_skills),
    ):
        for name in names:
            _merge_requirement(requirements, SkillRequirement(name=name, importance=importance))

    all_names = {
        _canonical(skill.name): skill.name
        for skill in extract_technical_skills({"job_description": request.job_description})
    }
    if not requirements:
        for canonical, source_name in all_names.items():
            if canonical is None:
                continue
            importance: SkillImportance = "unspecified"
            for sentence in re.split(r"[\n.;]", request.job_description):
                if not re.search(rf"(?<![\w+#]){re.escape(source_name)}(?![\w])", sentence, re.I):
                    continue
                if _OPTIONAL_CUE.search(sentence):
                    importance = (
                        "nice_to_have"
                        if re.search(r"\b(nice\s+to\s+have|optional)\b", sentence, re.I)
                        else "preferred"
                    )
                elif _REQUIRED_CUE.search(sentence):
                    importance = "required"
                break
            _merge_requirement(requirements, SkillRequirement(name=source_name, importance=importance))
    else:
        for canonical, source_name in all_names.items():
            if canonical and canonical not in requirements:
                _merge_requirement(requirements, SkillRequirement(name=source_name))
    return list(requirements.values())


def _merge_requirement(
    requirements: dict[str, SkillRequirement],
    requirement: SkillRequirement,
) -> None:
    canonical = _canonical(requirement.name)
    if canonical is None:
        return
    order: dict[SkillImportance, int] = {
        "unspecified": 0,
        "nice_to_have": 1,
        "preferred": 2,
        "required": 3,
    }
    existing = requirements.get(canonical)
    if existing is None or order[requirement.importance] > order[existing.importance]:
        requirements[canonical] = requirement.model_copy(update={"name": canonical})


def _canonical(skill: str) -> str | None:
    return canonicalize_skill(skill)


def _append_unique(values: list[str], value: str) -> None:
    if value not in values:
        values.append(value)
