"""Builds a self-contained page with questions for people.

Usage: page.py <set> test|drawing. Output: ../out/test.html or ../out/drawing.html
"""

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


def recognise(folder: Path, names: list[str], rng: random.Random) -> list[dict]:
    items = []
    for name in names:
        order = ["original", "other0", "other1", "other2"]
        rng.shuffle(order)
        shape = Image.open(folder / f"{name}-original.jpg").size  # a different shape would give the answer away
        items.append({"name": name, "shown": embedded(folder / f"{name}-{BEST}.jpg", 720), "right": order.index("original"),
                      "options": [embedded(folder / f"{name}-{key}.jpg", 520, shape) for key in order]})
    return items


def prefer(folder: Path, names: list[str], rng: random.Random, candidate: str, rival: str) -> list[dict]:
    items = []
    for name in names:
        pair = [candidate, rival]
        rng.shuffle(pair)
        items.append({"name": name, "shown": embedded(folder / f"{name}-original.jpg", 720), "right": pair.index(candidate),
                      "options": [embedded(folder / f"{name}-{key}.jpg", 720) for key in pair]})
    return items


def main() -> None:
    folder, kind, rng = ROOT.parent / "out" / sys.argv[1], sys.argv[2], random.Random(4)
    names = [item["name"] for item in json.loads((ROOT / "data" / sys.argv[1] / "chosen.json").read_text())]
    rng.shuffle(names)
    choose = "Na górze jest prawdziwe zdjęcie, a pod nim dwie wersje. Wskaż tę, którą wolisz dostać."
    if kind == "test":
        parts = [
            {"intro": "Zobaczysz obrazy narysowane przez AI z jednego pakietu radiowego. Pod każdym są cztery zdjęcia: wskaż to, "
                      "z którego powstał obraz. Nie zastanawiaj się długo.",
             "question": "Z którego zdjęcia powstał ten obraz?", "alt": "Obraz narysowany przez AI", "result": "Rozpoznane",
             "items": recognise(folder, names, rng)},
            {"intro": choose, "question": "Którą wersję wolisz dostać?", "alt": "Prawdziwe zdjęcie",
             "result": "Wersja narysowana lepsza od plamki", "items": prefer(folder, names, rng, BEST, "blur")},
        ]
    else:
        parts = [
            {"intro": "Porównujemy dwa sposoby przesyłania zdjęcia. " + choose, "question": "Który obraz wolisz dostać?",
             "alt": "Prawdziwe zdjęcie", "result": "Obraz z rysunku lepszy", "items": prefer(folder, names, rng, "d-both2-ai", "d-blur-ai")},
            {"intro": "Teraz to, co widać od razu, zanim AI skończy rysować. " + choose, "question": "Który podgląd wolisz zobaczyć?",
             "alt": "Prawdziwe zdjęcie", "result": "Podgląd z rysunkiem lepszy", "items": prefer(folder, names, rng, "d-preview", "blur")},
        ]
    page = (ROOT / "page.html").read_text().replace("/*DATA*/null", json.dumps(parts))
    target = ROOT.parent / f"out/{kind}.html"
    target.write_text(page)
    print(target.name, len(names), "photos,", len(page) // 1024, "KB")


if __name__ == "__main__":
    main()
