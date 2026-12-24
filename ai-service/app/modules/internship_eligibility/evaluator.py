from app.models.internship_eligibility import (
    EligibilityReason,
    InternshipCandidate,
    InternshipEligibilityRequest,
    InternshipEligibilityResponse,
    InternshipRequirements,
)
from app.modules.resume_matching.engine import canonicalize_skill
from app.modules.skill_extraction.extractor import extract_technical_skills


class InternshipEligibilityChecker:
    def evaluate(
        self,
        request: InternshipEligibilityRequest,
        extracted_requirements: InternshipRequirements,
    ) -> InternshipEligibilityResponse:
        requirements = _merge_requirements(request.requirements, extracted_requirements)
        candidate = request.candidate
        reasons: list[EligibilityReason] = []

        _check_allowed_value(
            reasons, "graduation year", candidate.graduation_year,
            requirements.graduation_year_min, requirements.graduation_year_max,
        )
        if requirements.academic_years:
            _check_membership(
                reasons, "current academic year", candidate.current_academic_year,
                requirements.academic_years,
            )
        if requirements.degree_levels:
            _check_membership(reasons, "degree", candidate.degree_level, requirements.degree_levels)
        if requirements.duration_min_months is not None or requirements.duration_max_months is not None:
            _check_duration(reasons, candidate, requirements)
        _check_availability(reasons, candidate.internship_available)
        if requirements.minimum_experience_years is not None:
            _check_minimum(
                reasons, "experience",
                candidate.experience_years,
                requirements.minimum_experience_years,
                "years",
            )
        if requirements.locations:
            _check_location(reasons, candidate, requirements.locations)
        if requirements.work_modes:
            _check_membership(
                reasons, "work mode", candidate.preferred_work_modes,
                requirements.work_modes, list_value=True,
            )
        if requirements.technical_skills:
            _check_skills(reasons, candidate, requirements.technical_skills)

        if not any(reason.criterion != "internship availability" for reason in reasons):
            reasons.append(EligibilityReason(
                criterion="requirements",
                status="NEEDS_VERIFICATION",
                explanation="No explicit job eligibility requirements could be evaluated.",
            ))
        if any(reason.status == "NOT_MET" for reason in reasons):
            result_status = "NOT_ELIGIBLE"
        elif any(reason.status == "NEEDS_VERIFICATION" for reason in reasons):
            result_status = "NEEDS_VERIFICATION"
        else:
            result_status = "ELIGIBLE"
        explanation = {
            "ELIGIBLE": "All explicit requirements were checked and met.",
            "NOT_ELIGIBLE": "At least one explicit requirement is not met.",
            "NEEDS_VERIFICATION": (
                "The available profile or job information is incomplete. Confirm the "
                "items marked NEEDS_VERIFICATION before relying on this result."
            ),
        }[result_status]
        return InternshipEligibilityResponse(
            status=result_status,
            reasons=reasons,
            extracted_requirements=requirements,
            explanation=explanation,
        )


def _merge_requirements(
    explicit: InternshipRequirements,
    extracted: InternshipRequirements,
) -> InternshipRequirements:
    values = explicit.model_dump()
    extracted_values = extracted.model_dump()
    for name, value in extracted_values.items():
        if name in {"academic_years", "degree_levels", "locations", "work_modes", "technical_skills"}:
            values[name] = list(dict.fromkeys([*values[name], *value]))
        elif values[name] is None:
            values[name] = value
    return InternshipRequirements.model_validate(values)


def _check_allowed_value(reasons, label, value, minimum, maximum) -> None:
    if minimum is None and maximum is None:
        return
    if value is None:
        reasons.append(_unknown(label, "Candidate information was not provided."))
        return
    if (minimum is not None and value < minimum) or (maximum is not None and value > maximum):
        bounds = f"{minimum or 'any'} through {maximum or 'any'}"
        reasons.append(_not_met(label, f"Graduation year {value} is outside the required range {bounds}."))
    else:
        reasons.append(_met(label, f"Graduation year {value} meets the stated range."))


def _check_membership(reasons, label, value, allowed, list_value=False) -> None:
    if list_value:
        candidate_values = value or []
        if not candidate_values:
            reasons.append(_unknown(label, "Candidate preference or availability was not provided."))
            return
        matched = sorted(set(candidate_values) & set(allowed))
        if matched:
            reasons.append(_met(label, f"Compatible value supplied: {', '.join(matched)}."))
        else:
            reasons.append(_unknown(
                label,
                f"Profile preferences do not include {', '.join(allowed)}; confirm this is a hard restriction.",
            ))
        return
    if value is None:
        reasons.append(_unknown(label, "Candidate information was not provided."))
    elif value.upper() in {item.upper() for item in allowed}:
        reasons.append(_met(label, f"{value} meets the stated requirement."))
    else:
        reasons.append(_not_met(label, f"{value} is not among the accepted values: {', '.join(allowed)}."))


def _check_duration(reasons, candidate: InternshipCandidate, requirements: InternshipRequirements) -> None:
    available_min = candidate.available_duration_min_months
    available_max = candidate.available_duration_max_months
    if available_min is None and available_max is None:
        reasons.append(_unknown("internship duration", "Candidate availability duration was not provided."))
        return
    if (
        requirements.duration_min_months is not None
        and available_max is not None
        and available_max < requirements.duration_min_months
    ) or (
        requirements.duration_max_months is not None
        and available_min is not None
        and available_min > requirements.duration_max_months
    ):
        reasons.append(_not_met("internship duration", "Candidate availability does not overlap the required duration."))
    elif (
        requirements.duration_min_months is not None and available_min is None
    ) or (
        requirements.duration_max_months is not None and available_max is None
    ):
        reasons.append(_unknown("internship duration", "The available duration range is incomplete."))
    else:
        reasons.append(_met("internship duration", "Candidate availability overlaps the required duration."))


def _check_availability(reasons, available: bool | None) -> None:
    if available is None:
        reasons.append(_unknown("internship availability", "Candidate availability was not confirmed."))
    elif available:
        reasons.append(_met("internship availability", "Candidate is available for an internship."))
    else:
        reasons.append(_not_met("internship availability", "Candidate marked themselves unavailable for an internship."))


def _check_minimum(reasons, label, actual, minimum, unit) -> None:
    if actual is None:
        reasons.append(_unknown(label, "Candidate information was not provided."))
    elif actual >= minimum:
        reasons.append(_met(label, f"{actual:g} {unit} meets the minimum of {minimum:g} {unit}."))
    else:
        reasons.append(_not_met(label, f"{actual:g} {unit} is below the minimum of {minimum:g} {unit}."))


def _check_location(reasons, candidate: InternshipCandidate, locations: list[str]) -> None:
    if candidate.location is None:
        reasons.append(_unknown("location", "Candidate location was not provided."))
    elif any(place.casefold() in candidate.location.casefold() for place in locations):
        reasons.append(_met("location", f"Candidate location matches {candidate.location}."))
    elif candidate.open_to_relocation:
        reasons.append(_met("location", "Candidate is open to relocation."))
    elif "REMOTE" in {mode.upper() for mode in candidate.preferred_work_modes}:
        reasons.append(_met("location", "Candidate indicated remote work compatibility."))
    else:
        reasons.append(_unknown(
            "location",
            f"Candidate location does not match {', '.join(locations)}; confirm commuting or relocation.",
        ))


def _check_skills(reasons, candidate: InternshipCandidate, required_skills: list[str]) -> None:
    present = {canonicalize_skill(skill) for skill in candidate.skills}
    present.update(
        canonicalize_skill(skill.name)
        for skill in extract_technical_skills({"resume": candidate.resume_text})
    )
    confirmed_absent = {
        canonicalize_skill(skill) for skill in candidate.confirmed_missing_skills
    }
    not_met: list[str] = []
    unknown: list[str] = []
    conflicts: list[str] = []
    for skill in required_skills:
        canonical = canonicalize_skill(skill)
        if canonical in present and canonical in confirmed_absent:
            conflicts.append(skill)
            continue
        if canonical in present:
            continue
        if canonical in confirmed_absent or candidate.skill_inventory_complete:
            not_met.append(skill)
        else:
            unknown.append(skill)
    if not_met:
        reasons.append(_not_met(
            "technical requirements",
            f"Skills confirmed absent from the candidate's profile: {', '.join(not_met)}.",
        ))
    elif unknown:
        reasons.append(_unknown(
            "technical requirements",
            f"Confirm whether the candidate has: {', '.join(unknown)}.",
        ))
    if conflicts:
        reasons.append(_unknown(
            "technical requirements",
            f"Resume/profile evidence conflicts with a confirmed absence for: {', '.join(conflicts)}.",
        ))
    if not not_met and not unknown and not conflicts:
        reasons.append(_met("technical requirements", "All listed technical requirements appear in candidate skills."))


def _met(label: str, explanation: str) -> EligibilityReason:
    return EligibilityReason(criterion=label, status="MET", explanation=explanation)


def _not_met(label: str, explanation: str) -> EligibilityReason:
    return EligibilityReason(criterion=label, status="NOT_MET", explanation=explanation)


def _unknown(label: str, explanation: str) -> EligibilityReason:
    return EligibilityReason(criterion=label, status="NEEDS_VERIFICATION", explanation=explanation)
