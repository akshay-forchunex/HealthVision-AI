"""Analyses one camera frame at a time. Frames are never written to disk."""

import secrets
import time

from fastapi import APIRouter, Depends, Header, HTTPException, Request
from pydantic import BaseModel
from starlette.concurrency import run_in_threadpool

from app.config import Settings, get_settings
from app.detection.detector import DetectorUnavailable, get_detector
from app.detection.rules import StreamState, posture

MAX_FRAME_BYTES = 2_000_000
IDLE_SECONDS = 3600

router = APIRouter(prefix="/v1/streams", tags=["monitoring"])
streams: dict[str, StreamState] = {}


class Detected(BaseModel):
    posture: str
    confidence: float
    box: list[float]


class EventOut(BaseModel):
    type: str
    confidence: float


class FrameResult(BaseModel):
    people: list[Detected]
    events: list[EventOut]


def require_service_token(
    x_service_token: str = Header(default=""),
    settings: Settings = Depends(get_settings),
) -> None:
    expected = settings.service_token.get_secret_value()
    if not expected or not secrets.compare_digest(x_service_token, expected):
        raise HTTPException(status_code=401, detail="Invalid service token")


def detector():
    try:
        return get_detector()
    except DetectorUnavailable as error:
        raise HTTPException(status_code=503, detail=str(error)) from error


@router.post("/{stream_id}/frames", dependencies=[Depends(require_service_token)])
async def analyse(
    stream_id: str,
    request: Request,
    model=Depends(detector),
    settings: Settings = Depends(get_settings),
) -> FrameResult:
    frame = await request.body()
    if not frame or len(frame) > MAX_FRAME_BYTES:
        raise HTTPException(status_code=413, detail="Send one JPEG of at most 2 MB")
    try:
        people = await run_in_threadpool(model.detect, frame)
    except ValueError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error

    now = time.monotonic()
    for key in [k for k, s in streams.items() if now - s.last_update > IDLE_SECONDS]:
        del streams[key]
    state = streams.setdefault(stream_id, StreamState(immobility_seconds=settings.immobility_seconds))
    events = state.update(people, now)
    return FrameResult(
        people=[Detected(posture=posture(p), confidence=p.confidence, box=list(p.box)) for p in people],
        events=[EventOut(type=e.type, confidence=e.confidence) for e in events],
    )


@router.delete("/{stream_id}", status_code=204, dependencies=[Depends(require_service_token)])
def stop(stream_id: str) -> None:
    streams.pop(stream_id, None)
