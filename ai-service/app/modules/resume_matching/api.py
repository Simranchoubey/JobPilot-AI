import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, Request, status
from starlette.concurrency import run_in_threadpool

from app.core.config import Settings, get_settings
from app.core.security import require_ai_service_token
from app.models.matching import JobMatchRequest, JobMatchResponse
from app.modules.embedding_generation.provider import SentenceTransformerEmbeddingProvider
from app.modules.resume_matching.engine import ResumeMatchingEngine, weights_from_settings
from app.storage.job_match_store import JobMatchStore

logger = logging.getLogger(__name__)

router = APIRouter(
    prefix="/matches",
    tags=["resume matching"],
    dependencies=[Depends(require_ai_service_token)],
)


def get_matching_engine(
    request: Request,
    settings: Annotated[Settings, Depends(get_settings)],
) -> ResumeMatchingEngine:
    provider = getattr(request.app.state, "sentence_embedding_provider", None)
    if provider is None:
        provider = SentenceTransformerEmbeddingProvider(
            settings.match_embedding_model,
            settings.match_embedding_device,
        )
        request.app.state.sentence_embedding_provider = provider
    try:
        return ResumeMatchingEngine(provider, weights_from_settings(settings))
    except ValueError as exception:
        raise HTTPException(status_code=503, detail=str(exception)) from exception


def get_match_store(
    settings: Annotated[Settings, Depends(get_settings)],
) -> JobMatchStore:
    if not settings.ai_database_url:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="AI_DATABASE_URL must be configured to store matching results.",
        )
    return JobMatchStore(settings.ai_database_url)


@router.post(
    "",
    response_model=JobMatchResponse,
    summary="Calculate and store an explainable resume-to-job match",
)
async def calculate_match(
    request: JobMatchRequest,
    engine: Annotated[ResumeMatchingEngine, Depends(get_matching_engine)],
    store: Annotated[JobMatchStore, Depends(get_match_store)],
) -> JobMatchResponse:
    try:
        result = await run_in_threadpool(engine.calculate, request)
        await run_in_threadpool(store.save, result, engine.embedding_provider.model_name)
        return result
    except RuntimeError as exception:
        logger.exception("Could not load or run the local sentence embedding model")
        raise HTTPException(status_code=503, detail=str(exception)) from exception
    except (OSError, ValueError) as exception:
        logger.exception("Could not calculate or persist a resume match")
        raise HTTPException(status_code=503, detail="Match calculation or storage failed.") from exception


@router.get(
    "/{user_id}/{resume_id}/{job_id}",
    response_model=JobMatchResponse,
    summary="Get the most recently calculated resume-to-job match",
)
async def get_match(
    user_id: UUID,
    resume_id: UUID,
    job_id: UUID,
    store: Annotated[JobMatchStore, Depends(get_match_store)],
) -> JobMatchResponse:
    row = await run_in_threadpool(store.get, user_id, resume_id, job_id)
    if row is None:
        raise HTTPException(status_code=404, detail="No calculated match exists for these identifiers.")
    if row["recompute_pending"]:
        raise HTTPException(
            status_code=409,
            detail="This match is being recalculated after a resume, job, or preference change.",
        )
    return JobMatchResponse.model_validate(_stored_response(row))


def _stored_response(row: dict) -> dict:
    breakdown = row["score_breakdown"]
    return {
        "user_id": row["user_id"],
        "resume_id": row["resume_id"],
        "job_id": row["job_id"],
        "overall_score": row["overall_score"],
        "semantic_score": row["semantic_score"],
        "skill_score": row["skill_score"],
        "eligibility_score": row["eligibility_score"],
        "preference_score": row["preference_score"],
        "eligibility_status": row["eligibility_status"],
        "matched_skills": breakdown["matchedSkills"],
        "missing_skills": breakdown["missingSkills"],
        "strong_matching_areas": breakdown["strongMatchingAreas"],
        "weak_matching_areas": breakdown["weakMatchingAreas"],
        "explanation": breakdown["explanation"],
        "components": breakdown["components"],
        "calculation_timestamp": row["computed_at"],
        "score_disclaimer": breakdown["scoreDisclaimer"],
    }
