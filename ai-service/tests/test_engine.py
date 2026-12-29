"""Checks with the real models. The first run downloads the weights, about 95 MB."""

import cv2
import numpy as np
import pytest
from skimage.data import astronaut

from app.engine import EMBEDDING_SIZE, FaceEngine, FaceError, cosine_distance, decode, threshold_from_env


def encode(image, extension=".jpg"):
    return cv2.imencode(extension, image)[1].tobytes()


@pytest.fixture(scope="module")
def engine():
    engine = FaceEngine(threshold_from_env())
    engine.warm_up()
    return engine


@pytest.fixture(scope="module")
def portrait():
    """Public-domain NASA portrait of Eileen Collins, shipped with scikit-image."""
    return cv2.cvtColor(astronaut(), cv2.COLOR_RGB2BGR)[0:300, 60:400]


def test_same_person_matches_under_different_light(engine, portrait):
    stored = engine.embed(encode(portrait))
    assert len(stored) == EMBEDDING_SIZE
    darker = cv2.convertScaleAbs(cv2.flip(portrait, 1), alpha=0.7)
    verified, distance = engine.matches(encode(darker), stored)
    assert verified, distance


def test_photo_without_a_face_is_rejected(engine):
    with pytest.raises(FaceError):
        engine.embed(encode(np.full((300, 300, 3), 127, np.uint8)))


def test_two_faces_are_rejected(engine, portrait):
    with pytest.raises(FaceError, match="More than one"):
        engine.embed(encode(np.hstack([portrait, portrait])))


@pytest.mark.parametrize("data", [b"", b"not an image"])
def test_unreadable_files_are_rejected(data):
    with pytest.raises(FaceError):
        decode(data)


def test_large_photos_are_shrunk():
    assert max(decode(encode(np.zeros((2000, 3000, 3), np.uint8))).shape) == 1280


def test_cosine_distance():
    assert cosine_distance([1, 0], [2, 0]) == pytest.approx(0)
    assert cosine_distance([1, 0], [0, 1]) == pytest.approx(1)
