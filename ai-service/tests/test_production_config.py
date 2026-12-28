import pytest
from pydantic import ValidationError

from app.core.config import Settings


def test_production_requires_a_nontrivial_internal_service_token() -> None:
    with pytest.raises(ValidationError, match="AI_SERVICE_TOKEN"):
        Settings(ai_service_env="prod", ai_service_token="short")

    settings = Settings(ai_service_env="production", ai_service_token="x" * 32)
    assert settings.ai_service_token == "x" * 32
