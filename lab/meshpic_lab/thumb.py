"""A blurred preview in about a hundred bytes: the strongest waves of brightness and two colour channels."""

from functools import lru_cache

import numpy as np
from PIL import Image, ImageFilter

from .caption import Table
from .rangecoder import MAX_TOTAL, Decoder, Encoder

LONG_SIDE = 32
STEPS = [round(6 * 1.19**i, 2) for i in range(16)]  # quantisation of brightness waves
SPREADS = [round(20 * 1.45**i, 1) for i in range(8)]  # how strong the waves are expected to be
LUMA_COUNTS = [24, 40, 60, 90, 130, 180, 240, 320]
CHROMA_COUNTS = [3, 6, 10, 15, 21, 28, 36, 45]
CHROMA_STEP = 1.3
CHROMA_SPREAD = 0.35
MAX_LEVEL = 40
DC_LEVELS = 64


def size_for(ratio: float) -> tuple[int, int]:
    """Width and height of the preview."""
    if ratio >= 1:
        return LONG_SIDE, max(8, round(LONG_SIDE / ratio))
    return max(8, round(LONG_SIDE * ratio)), LONG_SIDE


@lru_cache
def basis(n: int) -> np.ndarray:
    k, x = np.arange(n)[:, None], np.arange(n)[None, :]
    matrix = np.cos(np.pi * (2 * x + 1) * k / (2 * n)) * np.sqrt(2 / n)
    matrix[0] /= np.sqrt(2)
    return matrix


@lru_cache
def order(width: int, height: int) -> list[tuple[int, int, float]]:
    """Waves from the longest to the shortest, without the average; ties always in the same order."""
    waves = [(y, x, round((x * LONG_SIDE / width) ** 2 + (y * LONG_SIDE / height) ** 2, 6))
             for y in range(height) for x in range(width) if x or y]
    return [(y, x, distance**0.5) for y, x, distance in sorted(waves, key=lambda w: (w[2], w[0], w[1]))]


@lru_cache(maxsize=None)
def level_table(scale: int) -> Table:
    """Laplace-like frequencies of quantised levels, for an expected size of [scale] / 8 steps."""
    keep = max(1, 65536 * scale // (scale + 8))  # chance of going one level further, in 1/65536
    sizes, chance = [], 40000
    for _ in range(MAX_LEVEL + 1):
        sizes.append(max(1, chance // 16))
        chance = chance * keep // 65536
    total = 2 * sum(sizes) - sizes[0]
    if total > MAX_TOTAL - 2 * MAX_LEVEL:  # flat tables would be too big for the coder
        sizes = [max(1, size * (MAX_TOTAL - 2 * MAX_LEVEL) // total) for size in sizes]
    return Table([(0, sizes[0])] + [(sign * level, sizes[level]) for level in range(1, MAX_LEVEL + 1) for sign in (1, -1)])


def scale_for(spread: float, distance: float, step: float) -> int:
    return min(255, max(1, round(8 * spread * 4 / (distance**1.15 + 1) / step)))


def _planes(image: Image.Image, width: int, height: int) -> np.ndarray:
    small = image.convert("RGB").resize((width, height), Image.Resampling.BOX).convert("YCbCr")
    return np.asarray(small, dtype=np.float64).transpose(2, 0, 1) - 128


def _plan(settings: tuple[int, int, int, int], width: int, height: int):
    """Every wave to code, in order: plane, position, step and frequency table."""
    step_i, spread_i, luma_i, chroma_i = settings
    waves = order(width, height)
    for plane, count in ((0, LUMA_COUNTS[luma_i]), (1, CHROMA_COUNTS[chroma_i]), (2, CHROMA_COUNTS[chroma_i])):
        step = STEPS[step_i] * (CHROMA_STEP if plane else 1)
        spread = SPREADS[spread_i] * (CHROMA_SPREAD if plane else 1)
        for y, x, distance in waves[:count]:
            yield plane, y, x, step, level_table(scale_for(spread, distance, step))


def encode(image: Image.Image, ratio: float, limit: int) -> bytes:
    """Tries every setting and keeps the closest picture that fits in [limit] bytes."""
    width, height = size_for(ratio)
    planes = _planes(image, width, height)
    waves = np.stack([basis(height) @ plane @ basis(width).T for plane in planes])
    dc_step = 256 * np.sqrt(width * height) / DC_LEVELS
    weights = (1.0, 0.6, 0.6)
    best = None
    for step_i in range(len(STEPS)):
        for luma_i in range(len(LUMA_COUNTS)):
            for chroma_i in range(len(CHROMA_COUNTS)):
                for spread_i in range(len(SPREADS)):
                    settings = (step_i, spread_i, luma_i, chroma_i)
                    bits, gain = 13 + 18 + 2.0, 0.0
                    for plane, y, x, step, table in _plan(settings, width, height):
                        value = waves[plane, y, x]
                        level = max(-MAX_LEVEL, min(MAX_LEVEL, round(value / step)))
                        bits += _cost(table, level)
                        gain += weights[plane] * (value**2 - (value - level * step) ** 2)
                        if bits > limit * 8:
                            break
                    else:
                        if best is None or gain > best[0]:
                            best = (gain, settings)
    assert best is not None, "limit too small"
    settings = best[1]
    encoder = Encoder()
    for value, total in zip(settings, (16, 8, 8, 8)):
        encoder.encode(value, 1, total)
    for plane in range(3):
        level = round(waves[plane, 0, 0] / dc_step) + DC_LEVELS // 2
        encoder.encode(max(0, min(DC_LEVELS - 1, level)), 1, DC_LEVELS)
    for plane, y, x, step, table in _plan(settings, width, height):
        table.encode(encoder, max(-MAX_LEVEL, min(MAX_LEVEL, round(waves[plane, y, x] / step))))
    data = encoder.finish()
    assert len(data) <= limit
    return data


@lru_cache(maxsize=None)
def _costs(table: Table) -> dict[int, float]:
    return {symbol: float(-np.log2(size / table.starts[-1])) for symbol, size in zip(table.symbols, table.sizes)}


def _cost(table: Table, level: int) -> float:
    return _costs(table)[level]


def decode(data: bytes, ratio: float) -> Image.Image:
    """The small preview; [enlarge] makes it a soft picture. Never fails on damaged data."""
    width, height = size_for(ratio)
    decoder = Decoder(data)

    def uniform(total: int) -> int:
        value = decoder.target(total)
        decoder.consume(value, 1, total)
        return value

    settings = tuple(uniform(total) for total in (16, 8, 8, 8))
    waves = np.zeros((3, height, width))
    dc_step = 256 * np.sqrt(width * height) / DC_LEVELS
    for plane in range(3):
        waves[plane, 0, 0] = (uniform(DC_LEVELS) - DC_LEVELS // 2) * dc_step
    for plane, y, x, step, table in _plan(settings, width, height):
        waves[plane, y, x] = table.decode(decoder) * step
    planes = np.stack([basis(height).T @ plane @ basis(width) for plane in waves]) + 128
    pixels = np.clip(np.round(planes), 0, 255).astype(np.uint8).transpose(1, 2, 0)
    return Image.fromarray(pixels, "YCbCr").convert("RGB")


def enlarge(preview: Image.Image, size: tuple[int, int]) -> Image.Image:
    return preview.resize(size, Image.Resampling.BICUBIC)


def restore_colours(drawn: Image.Image, blurred: Image.Image, amount: float = 0.8) -> Image.Image:
    """Moves the soft, large-scale colours of [drawn] towards the preview; its details stay."""
    radius = max(drawn.size) / 14
    soft = [np.asarray(i.convert("RGB").filter(ImageFilter.GaussianBlur(radius)), dtype=np.float64) for i in (drawn, blurred)]
    pixels = np.asarray(drawn.convert("RGB"), dtype=np.float64) + amount * (soft[1] - soft[0])
    return Image.fromarray(np.clip(np.round(pixels), 0, 255).astype(np.uint8))
