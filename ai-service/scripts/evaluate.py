"""Measure accuracy on Labeled Faces in the Wild (LFW), a standard public face-matching benchmark.

    pip install -r requirements-dev.txt
    python scripts/evaluate.py

The first run downloads about 250 MB. Prints the false accept and false reject rate per threshold.
"""

import argparse
import os
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from sklearn.datasets import fetch_lfw_pairs, get_data_home

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from app.engine import FaceEngine, FaceError, cosine_distance, threshold_from_env  # noqa: E402

Pair = tuple[bool, Path, Path]


def load_pairs() -> list[Pair]:
    """Read the official pair list. The photos stay on disk until they are needed."""
    root = Path(get_data_home()) / "lfw_home"
    if not (root / "pairs.txt").exists():
        fetch_lfw_pairs(subset="10_folds")  # used only for its download

    def photo(name: str, number: str) -> Path:
        return root / "lfw_funneled" / name / f"{name}_{int(number):04d}.jpg"

    pairs = []
    for line in (root / "pairs.txt").read_text(encoding="utf-8").splitlines()[1:]:
        parts = line.split("\t")
        if len(parts) == 3:
            pairs.append((True, photo(parts[0], parts[1]), photo(parts[0], parts[2])))
        elif len(parts) == 4:
            pairs.append((False, photo(parts[0], parts[1]), photo(parts[2], parts[3])))
    return pairs


def measure(pairs: list[Pair]) -> list[tuple[bool, float | None]]:
    """Return (same person, distance) per pair. The distance is None when a photo was rejected."""
    engine = FaceEngine(threshold_from_env())
    engine.warm_up()
    rows = []
    for same, first, second in pairs:
        try:
            distance = cosine_distance(engine.embed(first.read_bytes()), engine.embed(second.read_bytes()))
        except FaceError:
            distance = None
        rows.append((same, distance))
    return rows


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--pairs", type=int, default=1000)
    parser.add_argument("--workers", type=int, default=4)
    args = parser.parse_args()

    pairs = load_pairs()
    order = np.random.default_rng(0).permutation(len(pairs))[: args.pairs]
    chosen = [pairs[i] for i in order]
    # Workers inherit this. Without it, each one starts a thread per core and they slow each other down.
    os.environ["TF_NUM_INTRAOP_THREADS"] = str(max(1, (os.cpu_count() or 1) // args.workers))
    with ProcessPoolExecutor(args.workers) as pool:
        parts = pool.map(measure, [chosen[i :: args.workers] for i in range(args.workers)])
        rows = [row for part in parts for row in part]

    same = np.array([d for is_same, d in rows if is_same and d is not None])
    different = np.array([d for is_same, d in rows if not is_same and d is not None])
    print(f"{len(same)} same-person pairs, {len(different)} different-person pairs, "
          f"{len(rows) - len(same) - len(different)} skipped (no face or several faces)")
    print("threshold  false accept  false reject")
    for threshold in (0.30, 0.40, 0.45, 0.50, 0.55, 0.60):
        print(f"{threshold:9.2f}  {np.mean(different <= threshold):12.2%}  {np.mean(same > threshold):12.2%}")


if __name__ == "__main__":
    main()
