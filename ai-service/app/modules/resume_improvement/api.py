from typing import Annotated

from fastapi import APIRouter, Depends

from app.core.security import require_ai_service_token
from app.models.resume_improvement import (
    ResumeImprovementRequest,
    ResumeImprovementResponse,
)
from app.modules.resume_improvement.engine import ResumeImprovementEngine

router = APIRouter(
    prefix="/resume-improvement",
    tags=["resume improvement"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_resume_improvement_engine() -> ResumeImprovementEngine:
    return ResumeImprovementEngine()


@router.post("/suggest", response_model=ResumeImprovementResponse)
def suggest_resume_improvements(
    request: ResumeImprovementRequest,
    engine: Annotated[ResumeImprovementEngine, Depends(get_resume_improvement_engine)],
) -> ResumeImprovementResponse:
    return engine.suggest(request)
