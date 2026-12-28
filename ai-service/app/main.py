import asyncio
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timezone

from fastapi import FastAPI
from pydantic import BaseModel

from app.core.config import get_settings
from app.modules.resume_parsing.api import router as resume_router
from app.modules.resume_improvement.api import router as resume_improvement_router
from app.modules.resume_matching.api import router as matching_router
from app.modules.resume_matching.worker import run_recompute_worker
from app.modules.skill_gap_analysis.api import router as skill_gap_router
from app.modules.internship_eligibility.api import router as internship_eligibility_router
from app.modules.suspicious_job_detection.api import router as suspicious_job_router

logger = logging.getLogger(__name__)


class HealthResponse(BaseModel):
    status: str
    service: str
    version: str
    environment: str
    timestamp: datetime


def create_app() -> FastAPI:
    settings = get_settings()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        worker: asyncio.Task[None] | None = None
        if settings.ai_database_url:
            worker = asyncio.create_task(run_recompute_worker(settings))
        else:
            logger.warning(
                "AI_DATABASE_URL is empty; PostgreSQL match storage and automatic "
                "match recomputation are disabled"
            )
        try:
            yield
        finally:
            if worker is not None:
                worker.cancel()
                try:
                    await worker
                except asyncio.CancelledError:
                    pass

    app = FastAPI(
        title="JobPilot AI Service",
        version=settings.ai_service_version,
        docs_url="/docs" if settings.ai_service_env == "dev" else None,
        redoc_url=None,
        lifespan=lifespan,
    )
    app.include_router(resume_router)
    app.include_router(resume_improvement_router)
    app.include_router(matching_router)
    app.include_router(skill_gap_router)
    app.include_router(internship_eligibility_router)
    app.include_router(suspicious_job_router)

    @app.get("/health", response_model=HealthResponse, tags=["system"])
    def health() -> HealthResponse:
        return HealthResponse(
            status="ok",
            service=settings.ai_service_name,
            version=settings.ai_service_version,
            environment=settings.ai_service_env,
            timestamp=datetime.now(timezone.utc),
        )

    return app


app = create_app()
