from typing import Annotated

from fastapi import APIRouter, Depends, Request

from app.core.security import require_ai_service_token
from app.models.internship_eligibility import (
    InternshipEligibilityRequest,
    InternshipEligibilityResponse,
)
from app.modules.internship_eligibility.evaluator import InternshipEligibilityChecker
from app.modules.internship_eligibility.requirements import extract_unstructured_requirements

router = APIRouter(
    prefix="/internship-eligibility",
    tags=["internship eligibility"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_eligibility_checker() -> InternshipEligibilityChecker:
    return InternshipEligibilityChecker()


@router.post("/evaluate", response_model=InternshipEligibilityResponse)
async def evaluate_internship_eligibility(
    body: InternshipEligibilityRequest,
    request: Request,
    checker: Annotated[InternshipEligibilityChecker, Depends(get_eligibility_checker)],
) -> InternshipEligibilityResponse:
    provider = getattr(request.app.state, "internship_requirement_provider", None)
    extracted = await extract_unstructured_requirements(body.job_description, provider)
    return checker.evaluate(body, extracted)
