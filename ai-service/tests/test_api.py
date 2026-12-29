"""API behaviour with a stub engine. No model is loaded."""

import json

import pytest
from fastapi.testclient import TestClient

from app.engine import FaceError
from app.main import MAX_UPLOAD_BYTES, app, get_engine

STORED = json.dumps([0.1] * 512)


class StubEngine:
    threshold = 0.3

    def embed(self, data):
        if data == b"no-face":
            raise FaceError("No face was detected")
        return [0.1] * 512

    def matches(self, data, stored):
        self.embed(data)
        return data == b"same", 0.1 if data == b"same" else 0.9


@pytest.fixture
def client():
    app.dependency_overrides[get_engine] = StubEngine
    yield TestClient(app)  # not used as a context manager, so the lifespan does not load the models
    app.dependency_overrides.clear()


def verify(client, image=b"same", stored=STORED):
    return client.post("/verify-face", files={"image": image}, data={"stored_embedding": stored})


def test_register_returns_the_embedding(client):
    body = client.post("/register-face", files={"image": b"face"}).json()
    assert len(body["embedding"]) == 512
    assert body["model"] == "Facenet512"


@pytest.mark.parametrize("image, expected", [(b"same", True), (b"other", False)])
def test_verify_reports_the_match(client, image, expected):
    response = verify(client, image)
    assert response.status_code == 200
    assert response.json()["verified"] is expected


def test_unusable_photo_is_422(client):
    assert client.post("/register-face", files={"image": b"no-face"}).status_code == 422
    assert verify(client, b"no-face").status_code == 422


@pytest.mark.parametrize("stored", ["not json", "5", "[1, 2]", '["a"]', json.dumps([float("nan")] * 512)])
def test_bad_stored_embedding_is_400(client, stored):
    assert verify(client, stored=stored).status_code == 400


def test_oversized_upload_is_413(client):
    assert client.post("/register-face", files={"image": b"x" * (MAX_UPLOAD_BYTES + 1)}).status_code == 413
