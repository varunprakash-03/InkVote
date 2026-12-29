# InkVote face service

A small FastAPI service that turns a face photo into an embedding and checks whether new photos show the same
person, present in front of the camera. The [backend](../backend) calls it. It stores and logs
no photos and no embeddings.

## How it works

1. **Detect:** YuNet finds the face and the eyes. Photos with no face, or with several, are rejected.
2. **Embed:** Facenet512 turns the aligned face into 512 numbers.
3. **Compare:** two embeddings match when their cosine distance is at most 0.50.

4. **Liveness:** YuNet also finds the nose and mouth corners, which show how far the head is turned. The caller asks
   for random turns and sends one photo for each.

Both models are pretrained and run through [DeepFace](https://github.com/serengil/deepface). Training a new one would
need millions of labelled faces and would be less accurate.

## Accuracy

Measured on 1,000 random pairs from the public LFW benchmark. In 78 of them a photo was rejected for showing no face or
several faces, which leaves 433 same-person and 489 different-person pairs.

| Threshold | Wrong person accepted | Right person rejected |
|---|---|---|
| 0.30 (DeepFace default) | 0.00% | 41.34% |
| 0.40 | 0.00% | 20.79% |
| **0.50 (used here)** | **0.41%** | **8.08%** |
| 0.55 | 1.02% | 5.54% |
| 0.60 | 2.66% | 3.00% |

A rejected voter can try again, and the backend locks verification after five failures. The 0.41% is only 2 of 489
pairs, so it is a rough estimate. LFW contains press photos, so webcam results will differ.

Repeat the measurement with `python scripts/evaluate.py`. It takes several minutes and downloads about 250 MB the first time.

## Liveness

The turn is the sideways position of the nose, measured along the lines between the eyes and the mouth, in units of eye
distance. A nose sticks out, so it moves when a head turns. On a flat photo it stays in place, because the whole face
tilts together. A turn must move it by at least 0.25.

| Measured on LFW | Result |
|---|---|
| Flat photos tilted strongly, 201 tries | Moved by 0.16 or less in 99% of tries, 0.20 at most |
| Turned face against a front photo of the same person, limit 0.55 | 5.9% of 169 pairs rejected |
| Turned face against a front photo of someone else, limit 0.55 | 1.4% of 2,003 pairs accepted |

Every photo must match the stored embedding. The limit is 0.05 higher for turned faces, which are harder to match. These
are press photos of people who were not following instructions, so expect different numbers with a webcam.

## Run it

The Docker Compose file in the root folder starts this service for you. To run it alone, use Python 3.12:

```bash
python -m venv .venv
.venv\Scripts\activate          # Linux and macOS: source .venv/bin/activate
pip install -r requirements-dev.txt
uvicorn app.main:app --port 8000
pytest
```

The first start downloads the model weights. `FACE_MATCH_THRESHOLD` changes the threshold.

## API

| Method | Path | Form fields | Response |
|---|---|---|---|
| POST | `/register-face` | `image` | `{"embedding": [...], "model": "Facenet512"}` |
| POST | `/verify-live` | `frames` (facing the camera, then one per step), `steps` (`LEFT`, `RIGHT` or `CENTER`, one field each), `stored_embedding` (JSON array) | `{"verified": false, "reason": "WRONG_TURN"}` |
| GET | `/health` | | `{"status": "ok"}` |

The reason is `NO_FACE`, `SEVERAL_FACES`, `WRONG_TURN`, `NOT_MATCHED`, or null when verified. An unusable photo gives 422
from `/register-face`, a malformed embedding 400 and a file over 5 MB 413.

## Known limitations

- **The liveness check is basic.** It stops printed photos and photos on a screen. A video with the right turns, a live
  deepfake or a mask may be accepted.
- **No authentication.** Keep the service on a private network, as the Compose file does.
- **Accuracy can differ between groups of people.** This has not been measured here.
