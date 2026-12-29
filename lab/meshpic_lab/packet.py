"""One picture in one radio packet. The layout is described in docs/PACKET.md."""

import struct
from dataclasses import dataclass

from PIL import Image

from . import thumb
from .caption import CaptionCodec

LIMIT = 165
VERSION, KIND_PICTURE = 1, 1
HEADER = 12
MAX_CAPTION = 50
RATIOS = [1.0, 5 / 4, 4 / 3, 3 / 2, 16 / 9, 2.0, 21 / 9, 4 / 5, 3 / 4, 2 / 3, 9 / 16, 1 / 2, 9 / 21]


class BadPacket(ValueError):
    """Not a picture this version can read."""


@dataclass
class Picture:
    sender: int
    number: int
    minutes: int
    ratio: float
    caption: str
    preview: Image.Image

    @property
    def seed(self) -> int:
        return (self.sender << 16 | self.number) & 0xFFFFFFFF


def pack(image: Image.Image, caption: str, codec: CaptionCodec, sender=1, number=1, minutes=0, limit=LIMIT) -> bytes:
    wanted = image.width / image.height
    ratio_i = min(range(len(RATIOS)), key=lambda i: abs(RATIOS[i] / wanted - 1))
    words = codec.encode_within(caption, min(255, MAX_CAPTION * limit // LIMIT))
    header = struct.pack("<BIH", VERSION << 4 | KIND_PICTURE, sender, number)
    header += minutes.to_bytes(3, "little") + bytes([ratio_i << 4, len(words)])
    return header + words + thumb.encode(image, RATIOS[ratio_i], limit - HEADER - len(words))


def unpack(data: bytes, codec: CaptionCodec) -> Picture:
    if len(data) < HEADER or data[0] != (VERSION << 4 | KIND_PICTURE):
        raise BadPacket("unknown version or kind")
    _, sender, number = struct.unpack_from("<BIH", data)
    ratio_i, length = data[10] >> 4, data[11]
    if ratio_i >= len(RATIOS) or HEADER + length > len(data):
        raise BadPacket("damaged header")
    words, rest = data[HEADER : HEADER + length], data[HEADER + length :]
    ratio = RATIOS[ratio_i]
    minutes = int.from_bytes(data[7:10], "little")
    return Picture(sender, number, minutes, ratio, codec.decode(words), thumb.decode(rest, ratio))
