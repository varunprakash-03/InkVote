"""API behaviour with a stub engine. No model is loaded."""

import json

import pytest
from fastapi.testclient import TestClient

from app.engine import FaceError, LiveResult
from app.main import MAX_UPLOAD_BYTES, app, get_engine

STORED = json.dumps([0.1] * 512)


class StubEngine:
    def embed(self, data):
        if data == b"no-face":
            raise FaceError("No face was detected")
        return [0.1] * 512

    def verify_live(self, frames, steps, stored):
        assert steps == ["LEFT", "CENTER"]
        return LiveResult(True) if set(frames) == {b"same"} else LiveResult(False, "NOT_MATCHED")


@pytest.fixture
def client():
    app.dependency_overrides[get_engine] = StubEngine
    yield TestClient(app)  # not used as a context manager, so the lifespan does not load the models
    app.dependency_overrides.clear()


def verify(client, frames=(b"same",) * 3, steps=("LEFT", "CENTER"), stored=STORED):
    return client.post(
        "/verify-live",
        files=[("frames", frame) for frame in frames],
        data={"stored_embedding": stored, "steps": list(steps)},
    )


def test_register_returns_the_embedding(client):
    body = client.post("/register-face", files={"image": b"face"}).json()
    assert len(body["embedding"]) == 512
    assert body["model"] == "Facenet512"


@pytest.mark.parametrize(
    "last, expected",
    [(b"same", {"verified": True, "reason": None}), (b"other", {"verified": False, "reason": "NOT_MATCHED"})],
)
def test_verify_reports_the_result(client, last, expected):
    response = verify(client, (b"same", b"same", last))
    assert response.status_code == 200
    assert response.json() == expected


def test_verify_needs_one_frame_per_step(client):
    assert verify(client, (b"same",) * 2).status_code == 400
    assert verify(client, steps=("LEFT", "JUMP")).status_code == 422


def test_unusable_photo_is_422(client):
    assert client.post("/register-face", files={"image": b"no-face"}).status_code == 422


@pytest.mark.parametrize("stored", ["not json", "5", "[1, 2]", '["a"]', json.dumps([float("nan")] * 512)])
def test_bad_stored_embedding_is_400(client, stored):
    assert verify(client, stored=stored).status_code == 400


def test_oversized_upload_is_413(client):
    assert client.post("/register-face", files={"image": b"x" * (MAX_UPLOAD_BYTES + 1)}).status_code == 413
