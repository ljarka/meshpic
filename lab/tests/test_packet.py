import random

import numpy as np
import pytest
from PIL import Image

from meshpic_lab import drawing, thumb
from meshpic_lab.caption import CaptionCodec, normalise
from meshpic_lab.packet import HEADER, LIMIT, RATIOS, BadPacket, pack, unpack
from meshpic_lab.rangecoder import MAX_TOTAL, Decoder, Encoder

CAPTION = "A black cat sleeping on a red sofa, next to a zażółć-like xylophonist's lamp, warm evening light"


@pytest.fixture(scope="session")
def codec():
    return CaptionCodec()


def noise(size=(120, 90), seed=1):
    return Image.fromarray(np.random.default_rng(seed).integers(0, 256, (size[1], size[0], 3), dtype=np.uint8))


def test_range_coder_returns_every_symbol():
    rng = random.Random(5)
    symbols = [(rng.randrange(total), total) for total in rng.choices([2, 7, 256, 65536], k=3000)]
    encoder = Encoder()
    for value, total in symbols:
        encoder.encode(value, 1, total)
    decoder = Decoder(encoder.finish())
    for value, total in symbols:
        assert decoder.target(total) == value
        decoder.consume(value, 1, total)


def test_caption_keeps_every_word(codec):
    assert normalise(codec.decode(codec.encode(CAPTION))) == normalise(CAPTION)
    assert codec.decode(codec.encode("")) == ""


def test_long_caption_is_cut_to_the_limit(codec):
    data = codec.encode_within(CAPTION * 5, 50)
    assert len(data) <= 50
    assert normalise(CAPTION * 5)[:8] == normalise(codec.decode(data))[:8]


def test_even_noise_fits_in_one_packet(codec):
    for size in ((120, 90), (90, 160), (300, 100)):
        data = pack(noise(size), CAPTION, codec, sender=0xDEADBEEF, number=65535, minutes=2**24 - 1)
        assert len(data) <= LIMIT
        picture = unpack(data, codec)
        assert (picture.sender, picture.number, picture.minutes) == (0xDEADBEEF, 65535, 2**24 - 1)


def test_preview_keeps_place_and_colour(codec):
    image = Image.new("RGB", (400, 300), (30, 60, 200))
    image.paste((220, 40, 30), (0, 150, 200, 300))
    preview = unpack(pack(image, "a", codec), codec).preview
    left, right = preview.getpixel((6, 20)), preview.getpixel((26, 4))
    assert left[0] > 150 > left[2]
    assert right[2] > 130 > right[0]


def test_random_bytes_never_crash_the_decoder(codec):
    rng = random.Random(7)
    for i in range(3000):
        data = bytearray(rng.randbytes(rng.randrange(0, LIMIT + 1)))
        if i % 2 and len(data) >= HEADER:
            data[0], data[10], data[11] = 0x11, rng.randrange(len(RATIOS)) << 4, rng.randrange(len(data) - HEADER + 1)
        try:
            unpack(bytes(data), codec)
        except BadPacket:
            pass


def test_same_picture_gives_same_bytes():
    assert thumb.encode(noise(), 4 / 3, 100) == thumb.encode(noise(), 4 / 3, 100)


def test_every_level_table_fits_the_coder():
    assert max(thumb.level_table(scale).starts[-1] for scale in range(1, 256)) <= MAX_TOTAL


def test_strong_contrast_fits_in_one_packet(codec):
    """A real photo like this once made the frequency table too big."""
    for period in (2, 4, 8, 16, 32):
        stripes = np.indices((64, 64)).sum(axis=0) // period % 2 * 255
        image = Image.fromarray(np.stack([stripes, 255 - stripes, stripes], axis=2).astype(np.uint8))
        assert unpack(pack(image, "stripes", codec), codec).caption == "stripes"


def test_drawing_survives_the_trip():
    strokes = [[(3, 4), (30, 4), (30, 40)], [(79, 59), (60, 50)]]
    assert drawing.decode(drawing.encode(strokes)) == strokes
    rings = np.zeros((60, 80))
    for x in range(10, 71, 12):
        rings[10:50, x] = rings[10:50:39, 10:70] = 1.0
    for limit in (20, 60, 100):
        data = drawing.trace(rings, limit)
        assert len(data) <= limit and drawing.decode(data)
    rng = random.Random(3)
    for _ in range(500):
        drawing.draw(drawing.decode(rng.randbytes(rng.randrange(130))), 4 / 3, (320, 240))
