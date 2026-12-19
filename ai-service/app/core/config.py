from functools import lru_cache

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


@lru_cache
def get_settings() -> Settings:
    return Settings()
