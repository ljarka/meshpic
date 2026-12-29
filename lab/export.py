"""Writes what the app shares with the lab: the dictionary and test vectors for :core:codec."""

import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

from meshpic_lab import thumb
from meshpic_lab.caption import DEFAULT_PATH, CaptionCodec
from meshpic_lab.packet import RATIOS, pack, unpack

CODEC = Path(__file__).parent.parent / "core/codec/src"


def flat(items: list) -> list[str]:
    return [str(part) for item in items for part in item]


def painted(size: tuple[int, int], rng: random.Random) -> Image.Image:
    """A made-up picture: no photo may end up in the repository."""
    image = Image.new("RGB", size, tuple(rng.choices(range(256), k=3)))
    pen = ImageDraw.Draw(image)
    for _ in range(12):
        x, y = rng.randrange(size[0]), rng.randrange(size[1])
        pen.ellipse((x, y, x + rng.randrange(20, 200), y + rng.randrange(20, 200)), fill=tuple(rng.choices(range(256), k=3)))
    return image


def main() -> None:
    model, codec, rng = json.loads(DEFAULT_PATH.read_text()), CaptionCodec(), random.Random(11)
    lines = [" ".join(flat(model["words"]))] + [" ".join([word, *flat(items)]) for word, items in model["followers"].items()]
    (CODEC / "main/resources/meshpic/words-1.txt").write_text("\n".join(lines) + "\n")

    captions = ["", "one brown elephant walks across dry earth", "A black cat, next to a xylophonist's lamp",
                "two bicycles near an old brick wall in bright evening light", "zzz 42 qwerty-uiop , , a a a"]
    pictures = []
    for i, ratio in enumerate(RATIOS):
        image = painted((round(400 * ratio**0.5), round(400 / ratio**0.5)), rng)
        packet = pack(image, captions[i % len(captions)], codec, sender=0xDEADBEEF - i, number=65535 - i, minutes=1000 * i)
        got = unpack(packet, codec)
        pictures.append("|".join([packet.hex(), got.caption, str(got.preview.width), got.preview.tobytes().hex()]))
    (CODEC / "test/resources/pictures.txt").write_text("\n".join(pictures) + "\n")
    (CODEC / "test/resources/captions.txt").write_text("".join(f"{codec.encode(c).hex()}|{c}\n" for c in captions))

    sums = []
    for ratio in RATIOS:  # one number that changes if any frequency table is picked differently
        total, (width, height) = 7, thumb.size_for(ratio)
        for step in thumb.STEPS:
            for spread in thumb.SPREADS:
                for a, b in ((1, 1), (thumb.CHROMA_STEP, thumb.CHROMA_SPREAD)):
                    for _, _, distance in thumb.order(width, height):
                        total = (total * 31 + thumb.scale_for(spread * b, distance, step * a)) % 2**32
        sums.append(str(total))
    (CODEC / "test/resources/scales.txt").write_text("\n".join(sums) + "\n")
    print(len(lines), "lines in the dictionary,", len(pictures), "pictures")


if __name__ == "__main__":
    main()
