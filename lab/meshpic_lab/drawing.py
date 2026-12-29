"""A vector drawing in about a hundred bytes: strokes, stored as the points where they bend."""

import cv2
import numpy as np
from PIL import Image
from skimage.morphology import skeletonize

from .rangecoder import Decoder, Encoder
from .thumb import level_table

LONG_SIDE = 80
STEP = level_table(40)  # usual distance between two points of a stroke
MAX_STEP = 40
MORE = 7  # out of 8: another point follows in this stroke
Stroke = list[tuple[int, int]]


def grid_size(ratio: float) -> tuple[int, int]:
    return (LONG_SIDE, round(LONG_SIDE / ratio)) if ratio >= 1 else (round(LONG_SIDE * ratio), LONG_SIDE)


def encode(strokes: list[Stroke]) -> bytes:
    encoder, x, y = Encoder(), 0, 0
    for stroke in strokes:
        encoder.encode(0, 15, 16)  # one more stroke
        for i, (nx, ny) in enumerate(stroke):
            if i > 1:
                encoder.encode(0, MORE, 8)
            if i == 0:
                encoder.encode(nx, 1, 128)
                encoder.encode(ny, 1, 128)
            else:
                STEP.encode(encoder, nx - x)
                STEP.encode(encoder, ny - y)
            x, y = nx, ny
        encoder.encode(MORE, 1, 8)
    encoder.encode(15, 1, 16)
    return encoder.finish()


def decode(data: bytes, max_points: int = 400) -> list[Stroke]:
    """Never fails: damaged data gives a messy drawing of at most [max_points] points."""
    decoder, strokes, points = Decoder(data), [], 0

    def flag(size: int, total: int) -> bool:
        yes = decoder.target(total) < size
        decoder.consume(*((0, size) if yes else (size, total - size)), total)
        return yes

    def number() -> int:
        value = decoder.target(128)
        decoder.consume(value, 1, 128)
        return value

    while points < max_points and flag(15, 16):
        stroke = [(number(), number())]
        while True:
            x, y = stroke[-1]
            stroke.append((x + STEP.decode(decoder), y + STEP.decode(decoder)))
            points += 1
            if points >= max_points or not flag(MORE, 8):
                break
        strokes.append(stroke)
    return strokes


def _paths(lines: np.ndarray) -> list[np.ndarray]:
    """Follows thin lines, going straight on where they cross."""
    left = {(int(y), int(x)) for y, x in zip(*np.nonzero(lines))}
    around = [(dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1) if dy or dx]

    def near(cell):
        return [(cell[0] + dy, cell[1] + dx) for dy, dx in around if (cell[0] + dy, cell[1] + dx) in left]

    paths = []
    while left:
        start = min(left, key=lambda cell: (len(near(cell)) != 1, cell))
        path = [start]
        left.remove(start)
        while following := near(path[-1]):
            back = path[max(0, len(path) - 5)]
            heading = (path[-1][0] - back[0], path[-1][1] - back[1])
            best = max(following, key=lambda c: ((c[0] - path[-1][0]) * heading[0] + (c[1] - path[-1][1]) * heading[1])
                       / np.hypot(c[0] - path[-1][0], c[1] - path[-1][1]))
            path.append(best)
            left.remove(best)
        paths.append(np.array(path))
    return paths


def _simplify(path: np.ndarray, tolerance: float) -> Stroke:
    points = cv2.approxPolyDP(path[:, ::-1].astype(np.int32).reshape(-1, 1, 2), tolerance, False).reshape(-1, 2)
    stroke = [tuple(map(int, points[0]))]
    for x, y in points[1:]:  # long straight lines are split, a step has a limit
        px, py = stroke[-1]
        parts = -(-max(abs(x - px), abs(y - py)) // MAX_STEP) or 1
        stroke += [(round(px + (x - px) * i / parts), round(py + (y - py) * i / parts)) for i in range(1, parts + 1)]
    return stroke


def trace(line_map: np.ndarray, limit: int) -> bytes:
    """Picks the clearest lines of [line_map] that fit in [limit] bytes."""
    best_score, best = -1.0, encode([])
    for threshold in (0.25, 0.4, 0.55):
        lines = skeletonize(line_map > threshold * np.percentile(line_map, 99.5))
        paths = [path for path in _paths(lines) if len(path) >= 5]
        paths.sort(key=lambda path: -float(line_map[path[:, 0], path[:, 1]].sum()))
        for tolerance in (0.8, 1.2, 1.8):
            strokes, score, data = [], 0.0, encode([])
            for path in paths:
                wider = [*strokes, _simplify(path, tolerance)]
                if len(longer := encode(wider)) <= limit:
                    strokes, data = wider, longer
                    score += float(line_map[path[:, 0], path[:, 1]].sum()) * (1.1 - tolerance / 6)
            if score > best_score:
                best_score, best = score, data
    return best


def smooth(points: np.ndarray, rounds: int = 3) -> np.ndarray:
    """Rounds gentle bends; sharp corners stay, they are usually real."""
    for _ in range(rounds):
        if len(points) < 3:
            return points
        before, after = points[1:-1] - points[:-2], points[2:] - points[1:-1]
        lengths = np.linalg.norm(before, axis=1) * np.linalg.norm(after, axis=1)
        gentle = (before * after).sum(axis=1) > 0.35 * lengths  # turns of up to about 70 degrees
        rounded = [points[:1]]
        for i, point in enumerate(points[1:-1]):
            rounded.append(np.array([point - before[i] / 4, point + after[i] / 4]) if gentle[i] else point[None])
        points = np.concatenate([*rounded, points[-1:]])
    return points


def draw(strokes: list[Stroke], ratio: float, size: tuple[int, int], thickness: int = 4, ink=255, paper=0) -> Image.Image:
    width, height = grid_size(ratio)
    canvas = np.full((size[1], size[0]), paper, dtype=np.uint8)
    for stroke in strokes:
        points = np.array([((x + 0.5) * size[0] / width, (y + 0.5) * size[1] / height) for x, y in stroke])
        points = smooth(points)
        cv2.polylines(canvas, [np.round(points * 16).astype(np.int32)], False, ink, thickness, cv2.LINE_AA, shift=4)
    return Image.fromarray(canvas).convert("RGB")
