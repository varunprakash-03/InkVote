# InkVote face service

A small FastAPI service that turns a face photo into an embedding and checks whether a new photo shows the same
person. The [backend](../backend) calls it. It stores and logs
no photos and no embeddings.

## How it works

1. **Detect:** YuNet finds the face and the eyes. Photos with no face, or with several, are rejected.
2. **Embed:** Facenet512 turns the aligned face into 512 numbers.
3. **Compare:** two embeddings match when their cosine distance is at most 0.50.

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
| POST | `/verify-face` | `image`, `stored_embedding` (JSON array) | `{"verified": true, "distance": 0.21, "threshold": 0.5}` |
| GET | `/health` | | `{"status": "ok"}` |

An unusable photo gives 422, a malformed embedding 400 and a file over 5 MB 413.

## Known limitations

- **No liveness check.** A printed photo or a video of the right person may be accepted.
- **No authentication.** Keep the service on a private network, as the Compose file does.
- **Accuracy can differ between groups of people.** This has not been measured here.
