"""Checks with the real models. The first run downloads the weights, about 95 MB."""

import cv2
import numpy as np
import pytest
from skimage.data import astronaut

from app.engine import (
    EMBEDDING_SIZE,
    MAX_FRONT_TURN,
    MIN_STEP_TURN,
    FaceEngine,
    FaceError,
    cosine_distance,
    decode,
    did_step,
    threshold_from_env,
    turn_from_landmarks,
)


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
    distance = cosine_distance(engine.embed(encode(darker)), stored)
    assert distance <= engine.threshold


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


def landmarks(yaw_degrees, flat=False):
    """Eyes, nose and mouth corners of a simple 3D head, turned to the person's own left and photographed."""
    nose_depth = 0 if flat else 0.55
    head = np.array([[-0.5, 0, 0], [0.5, 0, 0], [0, 0.55, nose_depth], [-0.4, 1.1, 0], [0.4, 1.1, 0]])
    yaw = np.radians(yaw_degrees)
    x = head[:, 0] * np.cos(yaw) + head[:, 2] * np.sin(yaw)
    depth = head[:, 2] * np.cos(yaw) - head[:, 0] * np.sin(yaw)
    zoom = 8 / (8 - depth)  # nearer points look bigger
    return np.column_stack([x * zoom, head[:, 1] * zoom]) * 100 + 300


def test_turning_a_head_is_seen_and_has_a_direction():
    front = turn_from_landmarks(landmarks(0))
    assert abs(front) < 0.01
    assert did_step("LEFT", turn_from_landmarks(landmarks(35)) - front)
    assert did_step("RIGHT", turn_from_landmarks(landmarks(-35)) - front)
    assert not did_step("LEFT", turn_from_landmarks(landmarks(-35)) - front)
    assert did_step("CENTER", turn_from_landmarks(landmarks(4)) - front)


@pytest.mark.parametrize("angle", [-60, -35, 35, 60])
def test_turning_a_flat_photo_does_not_count(angle):
    assert abs(turn_from_landmarks(landmarks(angle, flat=True))) < MIN_STEP_TURN / 2


def tilted_print(image, side):
    """The same photo held at an angle, so one side is further from the camera."""
    height, width = image.shape[:2]
    far, near = height * 0.18, 0
    left, right = (far, near) if side == "left" else (near, far)
    corners = np.float32([[0, 0], [width, 0], [width, height], [0, height]])
    target = np.float32(
        [[width * 0.2, left], [width * 0.8, right], [width * 0.8, height - right], [width * 0.2, height - left]]
    )
    matrix = cv2.getPerspectiveTransform(corners, target)
    return cv2.warpPerspective(image, matrix, (width, height), borderValue=(127, 127, 127))


@pytest.mark.parametrize("steps", [["LEFT", "RIGHT", "LEFT"], ["RIGHT", "CENTER", "RIGHT"]])
def test_a_photo_of_the_voter_fails_even_when_tilted(engine, portrait, steps):
    stored = engine.embed(encode(portrait))
    front = encode(portrait)
    assert abs(engine.head_turn(front)) <= MAX_FRONT_TURN
    for side in ("left", "right"):
        tilted = encode(tilted_print(portrait, side))
        assert engine.verify_live([front, tilted, tilted, tilted], steps, stored) == (False, "WRONG_TURN")


def test_the_right_moves_by_someone_else_fail(engine, portrait, monkeypatch):
    """A photo of the voter first, and another person's head for the turns."""
    stored = [-value for value in engine.embed(encode(portrait))]
    turns = iter([0.0, 0.4, 0.0])
    monkeypatch.setattr(engine, "head_turn", lambda frame: next(turns))
    frames = [encode(portrait)] * 3
    assert engine.verify_live(frames, ["LEFT", "CENTER"], stored) == (False, "NOT_MATCHED")


def test_every_frame_is_compared_with_the_voter(engine, monkeypatch):
    voter, stranger = [1.0, 0.0], [0.0, 1.0]
    monkeypatch.setattr(engine, "head_turn", lambda frame: {b"front": 0.0, b"left": 0.4, b"stranger": 0.4}[frame])
    monkeypatch.setattr(engine, "embed", lambda frame: stranger if frame == b"stranger" else voter)
    assert engine.verify_live([b"front", b"left"], ["LEFT"], voter) == (True, None)
    assert engine.verify_live([b"front", b"stranger"], ["LEFT"], voter) == (False, "NOT_MATCHED")


def test_unusable_frames_are_a_result(engine, portrait):
    front, empty = encode(portrait), encode(np.full((300, 300, 3), 127, np.uint8))
    crowd = encode(np.hstack([portrait, portrait]))
    assert engine.verify_live([front, empty], ["LEFT"], [1.0]) == (False, "NO_FACE")
    assert engine.verify_live([front, crowd], ["LEFT"], [1.0]) == (False, "SEVERAL_FACES")
    assert engine.verify_live([front, b"not an image"], ["LEFT"], [1.0]) == (False, "NO_FACE")
