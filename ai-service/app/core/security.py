import secrets

from fastapi import HTTPException, Security, status
from fastapi.security import APIKeyHeader

from app.core.config import get_settings

service_token_header = APIKeyHeader(name="X-AI-Service-Token", auto_error=False)


def require_ai_service_token(
    supplied_token: str | None = Security(service_token_header),
) -> None:
    configured_token = get_settings().ai_service_token
    if not configured_token:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The AI service token is not configured.",
        )
    if supplied_token is None or not secrets.compare_digest(supplied_token, configured_token):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="A valid AI service token is required.",
            headers={"WWW-Authenticate": "APIKey"},
        )
