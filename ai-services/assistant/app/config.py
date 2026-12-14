from functools import lru_cache

from pydantic import Field, SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Read from environment variables, or the root .env for local runs."""

    model_config = SettingsConfigDict(env_prefix="ASSISTANT_", env_file="../../.env", extra="ignore")

    service_name: str = "ai-assistant"
    host: str = "127.0.0.1"
    port: int = 8001
    service_token: SecretStr = Field(SecretStr(""), validation_alias="SERVICE_TOKEN")
    # Off by default: patient data leaves this machine only if someone turns it on.
    llm_enabled: bool = False
    model: str = "claude-opus-5-5"
    anthropic_api_key: SecretStr = Field(SecretStr(""), validation_alias="ANTHROPIC_API_KEY")


@lru_cache
def get_settings() -> Settings:
    return Settings()
