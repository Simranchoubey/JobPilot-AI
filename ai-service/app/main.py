from datetime import datetime, timezone

from fastapi import FastAPI
from pydantic import BaseModel

from app.core.config import get_settings


class HealthResponse(BaseModel):
    status: str
    service: str
    version: str
    environment: str
    timestamp: datetime


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title="JobPilot AI Service",
        version=settings.ai_service_version,
        docs_url="/docs" if settings.ai_service_env == "dev" else None,
        redoc_url=None,
    )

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
