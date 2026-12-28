from functools import lru_cache
from pathlib import Path
from urllib.parse import quote_plus

from pydantic import AliasChoices, Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    ai_service_name: str = "jobpilot-ai-service"
    ai_service_version: str = "0.1.0"
    ai_service_env: str = "dev"
    ai_service_port: int = 8000
    ai_log_level: str = "INFO"
    ai_service_token: str = ""
    embedding_model: str = "BAAI/bge-small-en-v1.5"
    llm_provider: str = "none"
    llm_api_key: str = ""
    llm_api_base_url: str = "https://api.openai.com/v1"
    llm_model: str = "gpt-4o-mini"
    resume_max_upload_bytes: int = Field(default=10 * 1024 * 1024, gt=0)
    resume_max_uncompressed_bytes: int = Field(default=50 * 1024 * 1024, gt=0)
    resume_max_pages: int = Field(default=100, gt=0)
    resume_storage_path: Path = Path("./private-resume-objects")
    match_skill_weight: float = Field(default=0.35, ge=0.0, le=1.0)
    match_semantic_weight: float = Field(default=0.35, ge=0.0, le=1.0)
    match_eligibility_weight: float = Field(default=0.20, ge=0.0, le=1.0)
    match_preference_weight: float = Field(default=0.10, ge=0.0, le=1.0)
    match_embedding_model: str = "sentence-transformers/all-MiniLM-L6-v2"
    match_embedding_device: str = "cpu"
    ai_database_url: str = Field(
        default="",
        validation_alias=AliasChoices("AI_DATABASE_URL", "DB_URL"),
    )
    postgres_host: str = ""
    postgres_port: int = Field(default=5432, gt=0, le=65535)
    postgres_db: str = ""
    postgres_user: str = ""
    postgres_password: str = ""
    match_recompute_poll_seconds: float = Field(default=2.0, gt=0.1, le=60.0)

    @model_validator(mode="after")
    def validate_match_weights(self) -> "Settings":
        if not self.ai_database_url and self.postgres_host and self.postgres_db and self.postgres_user and self.postgres_password:
            user = quote_plus(self.postgres_user)
            password = quote_plus(self.postgres_password)
            self.ai_database_url = (
                f"postgresql://{user}:{password}@{self.postgres_host}:{self.postgres_port}/{self.postgres_db}"
            )

        if self.ai_service_env.lower() in {"prod", "production"}:
            if len(self.ai_service_token) < 32:
                raise ValueError("AI_SERVICE_TOKEN must contain at least 32 characters in production.")

        weights = (
            self.match_skill_weight,
            self.match_semantic_weight,
            self.match_eligibility_weight,
            self.match_preference_weight,
        )
        if not abs(sum(weights) - 1.0) < 1e-9:
            raise ValueError("Match weights must sum to 1.")
        return self


@lru_cache
def get_settings() -> Settings:
    return Settings()
