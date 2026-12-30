"""HTTP API for face embedding and matching. It is stateless: no image or embedding is stored or logged."""

import json
import math
from contextlib import asynccontextmanager
from typing import Annotated

from fastapi import Depends, FastAPI, File, Form, HTTPException, Request, UploadFile
from pydantic import BaseModel

from app.engine import EMBEDDING_SIZE, MODEL, FaceEngine, FaceError, Reason, Step, threshold_from_env

MAX_UPLOAD_BYTES = 5 * 1024 * 1024
MAX_STEPS = 5


@asynccontextmanager
async def lifespan(app: FastAPI):
    engine = FaceEngine(threshold_from_env())
    engine.warm_up()
    app.state.engine = engine
    yield


app = FastAPI(title="InkVote face service", lifespan=lifespan)


class RegisterResponse(BaseModel):
    embedding: list[float]
    model: str


class VerifyResponse(BaseModel):
    verified: bool
    reason: Reason | None


def get_engine(request: Request) -> FaceEngine:
    return request.app.state.engine


Engine = Annotated[FaceEngine, Depends(get_engine)]


def read_image(image: UploadFile) -> bytes:
    data = image.file.read(MAX_UPLOAD_BYTES + 1)
    if len(data) > MAX_UPLOAD_BYTES:
        raise HTTPException(413, "The image is larger than 5 MB")
    return data


def parse_embedding(raw: str) -> list[float]:
    try:
        values = [float(value) for value in json.loads(raw)]
    except (ValueError, TypeError) as error:
        raise HTTPException(400, "stored_embedding must be a JSON array of numbers") from error
    if len(values) != EMBEDDING_SIZE or not all(map(math.isfinite, values)):
        raise HTTPException(400, f"stored_embedding must hold {EMBEDDING_SIZE} finite numbers")
    return values


# Plain `def` endpoints run in a thread pool, so a slow model call does not block /health.
@app.post("/register-face")
def register_face(image: Annotated[UploadFile, File()], engine: Engine) -> RegisterResponse:
    try:
        return RegisterResponse(embedding=engine.embed(read_image(image)), model=MODEL)
    except FaceError as error:
        raise HTTPException(422, str(error)) from error


@app.post("/verify-live")
def verify_live(
    frames: Annotated[list[UploadFile], File()],
    steps: Annotated[list[Step], Form(min_length=1, max_length=MAX_STEPS)],
    stored_embedding: Annotated[str, Form()],
    engine: Engine,
) -> VerifyResponse:
    """The first frame faces the camera, then one frame per step. A bad photo is a result, not an error."""
    stored = parse_embedding(stored_embedding)
    if len(frames) != len(steps) + 1:
        raise HTTPException(400, "Send one frame facing the camera and one for each step")
    result = engine.verify_live([read_image(frame) for frame in frames], steps, stored)
    return VerifyResponse(verified=result.verified, reason=result.reason)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
