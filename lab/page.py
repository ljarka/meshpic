"""Builds ../out/test.html: one self-contained page with the blind test. Usage: page.py <set>"""

import base64
import io
import json
import random
import sys
from pathlib import Path

from PIL import Image, ImageOps

ROOT = Path(__file__).parent
BEST = "short75c"


def embedded(path: Path, side: int, shape: tuple[int, int] | None = None) -> str:
    image = Image.open(path).convert("RGB")
    if shape:
        image = ImageOps.fit(image, shape)
    image.thumbnail((side, side))
    buffer = io.BytesIO()
    image.save(buffer, "JPEG", quality=85)
    return "data:image/jpeg;base64," + base64.b64encode(buffer.getvalue()).decode()


def main() -> None:
    folder, rng = ROOT.parent / "out" / sys.argv[1], random.Random(4)
    names = [item["name"] for item in json.loads((folder / "results.json").read_text())]
    rng.shuffle(names)
    find, prefer = [], []
    for name in names:
        order = ["original", "other0", "other1", "other2"]
        rng.shuffle(order)
        shape = Image.open(folder / f"{name}-original.jpg").size  # a different shape would give the answer away
        find.append({"name": name, "shown": embedded(folder / f"{name}-{BEST}.jpg", 720), "right": order.index("original"),
                     "options": [embedded(folder / f"{name}-{key}.jpg", 520, shape) for key in order]})
        pair = ["blur", BEST]
        rng.shuffle(pair)
        prefer.append({"name": name, "shown": embedded(folder / f"{name}-original.jpg", 720), "right": pair.index(BEST),
                       "options": [embedded(folder / f"{name}-{key}.jpg", 720) for key in pair]})
    page = (ROOT / "page.html").read_text().replace("/*DATA*/null", json.dumps({"find": find, "prefer": prefer}))
    (ROOT.parent / "out/test.html").write_text(page)
    print(len(names), "photos,", len(page) // 1024, "KB")


if __name__ == "__main__":
    main()
