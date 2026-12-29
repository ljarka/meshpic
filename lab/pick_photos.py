"""Downloads test photos from COCO val2017: 12 targets, each with 3 look-alikes for the blind test.

Usage: pick_photos.py <set> <seed>
"""

import json
import random
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache
from pathlib import Path

import numpy as np
import torch
from PIL import Image
from transformers import CLIPModel, CLIPProcessor

ROOT = Path(__file__).parent
GROUPS = {
    "landscape": ["mountain", "beach", "lake", "ocean", "valley", "sunset"],
    "animal": ["cat", "dog", "horse", "elephant", "giraffe", "bird"],
    "food": ["pizza", "cake", "sandwich", "salad", "fruit", "soup"],
    "building": ["building", "tower", "church", "street", "house"],
    "interior": ["bedroom", "kitchen", "bathroom", "living", "couch"],
    "object": ["bicycle", "motorcycle", "truck", "train", "boat", "airplane", "vase"],
}
POOL, TARGETS = 45, 2


@lru_cache
def clip():
    folder = ROOT / "models/clip"
    return CLIPModel.from_pretrained(folder).to("mps").eval(), CLIPProcessor.from_pretrained(folder)


def clip_vectors(images: list[Image.Image]) -> np.ndarray:
    model, processor = clip()
    inputs = processor(images=images, return_tensors="pt").to("mps")
    with torch.no_grad():
        out = model.visual_projection(model.vision_model(**inputs).pooler_output)
    return torch.nn.functional.normalize(out, dim=-1).cpu().numpy()


def main() -> None:
    info = json.loads((ROOT / "data/annotations/instances_val2017.json").read_text())
    captions: dict[int, list[str]] = {}
    for item in json.loads((ROOT / "data/annotations/captions_val2017.json").read_text())["annotations"]:
        captions.setdefault(item["image_id"], []).append(item["caption"].lower())
    people = {a["image_id"] for a in info["annotations"] if a["category_id"] == 1}
    name, seed = sys.argv[1], int(sys.argv[2])
    # Photos of the other sets are left out, so that tuning on one set can't help on another.
    taken = {int(Path(photo).stem) for path in (ROOT / "data").glob("*/chosen.json") if path.parent.name != name
             for item in json.loads(path.read_text()) for photo in (item["photo"], *item["alike"])}
    rng, chosen = random.Random(seed), []
    folder = ROOT / "data/photos"
    folder.mkdir(exist_ok=True)
    pools = {}
    for group, words in GROUPS.items():
        fits = [i for i in info["images"] if i["id"] not in people | taken
                and sum(any(w in c.replace(".", "").split() for w in words) for c in captions[i["id"]]) >= 4]
        pools[group] = rng.sample(fits, min(POOL, len(fits)))
        taken |= {i["id"] for i in pools[group]}

    def fetch(item: dict) -> None:
        path = folder / item["file_name"]
        if not path.exists():
            path.write_bytes(urllib.request.urlopen(item["coco_url"].replace("https", "http"), timeout=30).read())

    with ThreadPoolExecutor(8) as executor:
        list(executor.map(fetch, [i for pool in pools.values() for i in pool]))
    for group, pool in pools.items():
        names = [i["file_name"] for i in pool]
        likeness = (v := clip_vectors([Image.open(folder / n).convert("RGB") for n in names])) @ v.T
        used: set[int] = set()
        for target in range(len(names)):
            if len(used) >= 4 * TARGETS or target in used:
                continue
            alike = [int(i) for i in np.argsort(-likeness[target]) if i != target and i not in used][:3]
            if len(alike) < 3:
                break
            used |= {target, *alike}
            chosen.append({"name": f"{group}-{len(used) // 4}", "group": group, "photo": names[target],
                           "alike": [names[i] for i in alike], "closest": round(float(likeness[target, alike[0]]), 2)})
        print(group, len(names), "photos", file=sys.stderr)
    (ROOT / "data" / name).mkdir(exist_ok=True)
    (ROOT / "data" / name / "chosen.json").write_text(json.dumps(chosen, indent=1))


if __name__ == "__main__":
    main()
