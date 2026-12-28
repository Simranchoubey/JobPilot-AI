from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException, Request, status

from app.core.config import get_settings
from app.core.security import require_ai_service_token
from app.models.suspicious_job import (
    SuspiciousJobAssessment,
    SuspiciousJobRequest,
    SuspiciousJobTextProvider,
)
from app.modules.suspicious_job_detection.evaluator import SuspiciousJobEvaluator
from app.modules.suspicious_job_detection.provider import OpenAICompatibleTextProvider

router = APIRouter(
    prefix="/suspicious-jobs",
    tags=["suspicious job detection"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_evaluator() -> SuspiciousJobEvaluator:
    return SuspiciousJobEvaluator()


@router.post("/assess", response_model=SuspiciousJobAssessment)
async def assess_suspicious_job(
    body: SuspiciousJobRequest,
    request: Request,
    evaluator: Annotated[SuspiciousJobEvaluator, Depends(get_evaluator)],
) -> SuspiciousJobAssessment:
    provider: SuspiciousJobTextProvider | None = getattr(
        request.app.state, "suspicious_job_text_provider", None
    )
    settings = get_settings()
    if provider is None and settings.llm_provider.lower() in {"openai", "openai-compatible"}:
        if not settings.llm_api_key:
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="AI-assisted job text analysis is enabled but its API key is missing.",
            )
        provider = OpenAICompatibleTextProvider(
            settings.llm_api_base_url,
            settings.llm_api_key,
            settings.llm_model,
        )
    elif provider is None and settings.llm_provider.lower() != "none":
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The configured AI text provider is not supported.",
        )
    return await evaluator.evaluate(body, provider)
