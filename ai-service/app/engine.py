"""Face detection and embedding with pretrained models, through DeepFace.

Detector: YuNet finds the face and the eyes, which are used to align it.
Embedder: Facenet512 turns the aligned face into 512 numbers.
Two photos of one person give vectors that point in nearly the same direction.

Liveness: YuNet also finds the nose and mouth corners, which show how far the head is turned.
"""

import os
import threading
from pathlib import Path
from typing import Literal, NamedTuple

# Read when the libraries are imported. DeepFace logs emoji, which crashes on a redirected Windows console.
os.environ.setdefault("DEEPFACE_LOG_LEVEL", "40")
os.environ.setdefault("TF_CPP_MIN_LOG_LEVEL", "2")
# With oneDNN on, one embedding took 3.5 s instead of 0.3 s on the development machine.
os.environ.setdefault("TF_ENABLE_ONEDNN_OPTS", "0")

import cv2  # noqa: E402
import numpy as np  # noqa: E402
from deepface import DeepFace  # noqa: E402
from deepface.commons.folder_utils import get_deepface_home  # noqa: E402

MODEL = "Facenet512"
DETECTOR = "yunet"
DETECTOR_SCORE = 0.8
EMBEDDING_SIZE = 512
MAX_SIDE = 1280
MAX_PIXELS = 25_000_000

Step = Literal["LEFT", "RIGHT", "CENTER"]
Reason = Literal["NO_FACE", "SEVERAL_FACES", "WRONG_TURN", "NOT_MATCHED"]

# Head turn in units of eye distance. See "Liveness" in the README for the measurements.
MAX_FRONT_TURN = 0.20
MIN_STEP_TURN = 0.25
MAX_CENTER_TURN = 0.15
# A turned face is harder to match, so those frames may be a little further from the stored embedding.
TURNED_ALLOWANCE = 0.05


class FaceError(ValueError):
    """The image cannot be used. The message is safe to return to the caller."""

    def __init__(self, message: str, reason: Reason = "NO_FACE"):
        super().__init__(message)
        self.reason = reason


class LiveResult(NamedTuple):
    verified: bool
    reason: Reason | None = None


class FaceEngine:
    def __init__(self, threshold: float):
        self.threshold = threshold
        # The detector keeps its input size as shared state, so calls must not overlap.
        self._lock = threading.Lock()
        self._landmarks = None

    def warm_up(self) -> None:
        """Load both models at startup, so the first voter does not wait for them."""
        DeepFace.build_model(MODEL)
        DeepFace.build_model(DETECTOR, task="face_detector")  # downloads the file used below
        # DeepFace returns only the eyes. OpenCV runs the same model and also gives the nose and mouth.
        weights = Path(get_deepface_home()) / ".deepface" / "weights" / "face_detection_yunet_2023mar.onnx"
        self._landmarks = cv2.FaceDetectorYN.create(str(weights), "", (320, 320), DETECTOR_SCORE)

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
            raise FaceError("More than one face was detected", "SEVERAL_FACES")
        return [float(value) for value in faces[0]["embedding"]]

    def head_turn(self, image_bytes: bytes) -> float:
        image = decode(image_bytes)
        height, width = image.shape[:2]
        with self._lock:
            self._landmarks.setInputSize((width, height))
            faces = self._landmarks.detect(image)[1]
        if faces is None:
            raise FaceError("No face was detected")
        if len(faces) != 1:
            raise FaceError("More than one face was detected", "SEVERAL_FACES")
        return turn_from_landmarks(faces[0][4:14].reshape(5, 2))

    def verify_live(self, frames: list[bytes], steps: list[Step], stored: list[float]) -> LiveResult:
        """The first frame faces the camera. Each later one must show the step asked for.

        Every frame is also compared with the stored embedding. Otherwise someone could show a photo of
        the voter first, and then turn their own head.
        """
        try:
            front, *turns = [self.head_turn(frame) for frame in frames]
            if abs(front) > MAX_FRONT_TURN or not all(
                did_step(step, turn - front) for step, turn in zip(steps, turns, strict=True)
            ):
                return LiveResult(False, "WRONG_TURN")
            for frame, step in zip(frames, ["CENTER", *steps], strict=True):
                limit = self.threshold + (0 if step == "CENTER" else TURNED_ALLOWANCE)
                if cosine_distance(self.embed(frame), stored) > limit:
                    return LiveResult(False, "NOT_MATCHED")
        except FaceError as error:
            return LiveResult(False, error.reason)
        return LiveResult(True)


def turn_from_landmarks(points: np.ndarray) -> float:
    """How far the nose sits to the side of the face's middle line, in units of eye distance.

    Positive means the person turned to their own left. The nose sticks out, so it moves sideways when a
    head turns. On a flat photo it stays in place however the photo is tilted, because the position is
    measured along the lines between the eyes and the mouth, which tilt with it.
    """
    eye_a, eye_b, nose, mouth_a, mouth_b = np.asarray(points, dtype=np.float64)  # left to right in the image
    across, down = eye_b - eye_a, (mouth_a + mouth_b) / 2 - eye_a
    try:
        x, y = np.linalg.solve(np.column_stack([across, down]), nose - eye_a)
    except np.linalg.LinAlgError as error:
        raise FaceError("No face was detected") from error
    return float(x + y / 2 - 0.5)


def did_step(step: Step, moved: float) -> bool:
    if step == "CENTER":
        return abs(moved) <= MAX_CENTER_TURN
    return moved >= MIN_STEP_TURN if step == "LEFT" else moved <= -MIN_STEP_TURN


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
