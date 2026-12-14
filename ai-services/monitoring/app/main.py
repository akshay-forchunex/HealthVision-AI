from fastapi import FastAPI

from app.api import frames, health

app = FastAPI(title="HealthVision Patient Monitoring", version="0.2.0")
app.include_router(health.router)
app.include_router(frames.router)
