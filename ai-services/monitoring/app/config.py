from functools import lru_cache

from pydantic import Field, SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Read from environment variables, or the root .env for local runs."""

    model_config = SettingsConfigDict(env_prefix="MONITORING_", env_file="../../.env", extra="ignore")

    service_name: str = "ai-monitoring"
    host: str = "127.0.0.1"
    port: int = 8002
    service_token: SecretStr = Field(SecretStr(""), validation_alias="SERVICE_TOKEN")
    model_path: str = "yolo11n-pose.pt"
    immobility_seconds: int = 600


@lru_cache
def get_settings() -> Settings:
    return Settings()
