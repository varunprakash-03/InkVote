"""Face detection and embedding with pretrained models, through DeepFace.

Detector: YuNet finds the face and the eyes, which are used to align it.
Embedder: Facenet512 turns the aligned face into 512 numbers.
Two photos of one person give vectors that point in nearly the same direction.
"""

import os
import threading

# Read when the libraries are imported. DeepFace logs emoji, which crashes on a redirected Windows console.
os.environ.setdefault("DEEPFACE_LOG_LEVEL", "40")
os.environ.setdefault("TF_CPP_MIN_LOG_LEVEL", "2")
# With oneDNN on, one embedding took 3.5 s instead of 0.3 s on the development machine.
os.environ.setdefault("TF_ENABLE_ONEDNN_OPTS", "0")

import cv2  # noqa: E402
import numpy as np  # noqa: E402
from deepface import DeepFace  # noqa: E402

MODEL = "Facenet512"
DETECTOR = "yunet"
EMBEDDING_SIZE = 512
MAX_SIDE = 1280
MAX_PIXELS = 25_000_000


class FaceError(ValueError):
    """The image cannot be used. The message is safe to return to the caller."""


class FaceEngine:
    def __init__(self, threshold: float):
        self.threshold = threshold
        # The detector keeps its input size as shared state, so calls must not overlap.
        self._lock = threading.Lock()

    def warm_up(self) -> None:
        """Load both models at startup, so the first voter does not wait for them."""
        DeepFace.build_model(MODEL)
        DeepFace.build_model(DETECTOR, task="face_detector")

    def embed(self, image_bytes: bytes) -> list[float]:
        image = decode(image_bytes)
        with self._lock:
            try:
                faces = DeepFace.represent(
                    image, model_name=MODEL, detector_backend=DETECTOR, enforce_detection=True, align=True
                )
            except ValueError as error:
                raise FaceError("No face was detected") from error
        if len(faces) != 1:
            raise FaceError("More than one face was detected")
        return [float(value) for value in faces[0]["embedding"]]

    def matches(self, image_bytes: bytes, stored: list[float]) -> tuple[bool, float]:
        distance = cosine_distance(self.embed(image_bytes), stored)
        return distance <= self.threshold, distance


def decode(image_bytes: bytes) -> np.ndarray:
    if not image_bytes:
        raise FaceError("The image is empty")
    try:
        image = cv2.imdecode(np.frombuffer(image_bytes, np.uint8), cv2.IMREAD_COLOR)
    except cv2.error as error:
        raise FaceError("The file is not a readable image") from error
    if image is None:
        raise FaceError("The file is not a readable image")
    height, width = image.shape[:2]
    if height * width > MAX_PIXELS:
        raise FaceError("The image is too large")
    scale = MAX_SIDE / max(height, width)
    if scale < 1:
        image = cv2.resize(image, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
    return image


def cosine_distance(a: list[float], b: list[float]) -> float:
    """0 means the same direction, 1 unrelated, 2 opposite."""
    x, y = np.asarray(a, dtype=np.float64), np.asarray(b, dtype=np.float64)
    norm = np.linalg.norm(x) * np.linalg.norm(y)
    if norm == 0:
        raise FaceError("The embedding is empty")
    return float(1 - np.dot(x, y) / norm)


def threshold_from_env() -> float:
    """0.50 comes from scripts/evaluate.py. DeepFace's own default of 0.30 rejected 41% of genuine pairs."""
    return float(os.getenv("FACE_MATCH_THRESHOLD", "0.50"))
