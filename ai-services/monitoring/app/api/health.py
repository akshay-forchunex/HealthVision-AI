from fastapi import APIRouter
from pydantic import BaseModel

from app.config import get_settings

router = APIRouter(tags=["health"])


class Health(BaseModel):
    status: str
    service: str


@router.get("/health")
def health() -> Health:
    """Reports that the process is up. No dependencies exist yet to check."""
    return Health(status="UP", service=get_settings().service_name)
