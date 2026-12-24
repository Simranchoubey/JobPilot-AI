from typing import Annotated

from fastapi import APIRouter, Depends

from app.core.security import require_ai_service_token
from app.models.skill_gap import SkillGapRequest, SkillGapResponse
from app.modules.skill_gap_analysis.analyzer import SkillGapAnalyzer

router = APIRouter(
    prefix="/skill-gaps",
    tags=["skill gap analysis"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_skill_gap_analyzer() -> SkillGapAnalyzer:
    return SkillGapAnalyzer()


@router.post("/analyze", response_model=SkillGapResponse)
def analyze_skill_gaps(
    request: SkillGapRequest,
    analyzer: Annotated[SkillGapAnalyzer, Depends(get_skill_gap_analyzer)],
) -> SkillGapResponse:
    return analyzer.analyze(request)
