"""HTTP API for face embedding and matching. It is stateless: no image or embedding is stored or logged."""

import json
import math
from contextlib import asynccontextmanager
from typing import Annotated

from fastapi import Depends, FastAPI, File, Form, HTTPException, Request, UploadFile
from pydantic import BaseModel

from app.engine import EMBEDDING_SIZE, MODEL, FaceEngine, FaceError, threshold_from_env

MAX_UPLOAD_BYTES = 5 * 1024 * 1024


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
    distance: float
    threshold: float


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


@app.post("/verify-face")
def verify_face(
    image: Annotated[UploadFile, File()], stored_embedding: Annotated[str, Form()], engine: Engine
) -> VerifyResponse:
    stored = parse_embedding(stored_embedding)
    try:
        verified, distance = engine.matches(read_image(image), stored)
    except FaceError as error:
        raise HTTPException(422, str(error)) from error
    return VerifyResponse(verified=verified, distance=distance, threshold=engine.threshold)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
