"""Packs each chosen photo, unpacks it as the receiver would and lets the image model draw. Usage: generate.py <set>. Output: ../out/<set>/.
"""

import json
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import torch
from diffusers import LatentConsistencyModelImg2ImgPipeline, LatentConsistencyModelPipeline
from PIL import Image

from meshpic_lab import thumb
from meshpic_lab.caption import CaptionCodec
from meshpic_lab.packet import pack, unpack
from pick_photos import clip_vectors

ROOT = Path(__file__).parent
OUT = ROOT.parent / "out"
STYLE = ", detailed realistic illustration, sharp focus"
STEPS = 8
VARIANTS = {  # caption, strength (none: drawn from words only), colours restored
    "words": ("long", None, False),
    "short75": ("short", 0.75, False),
    "short75c": ("short", 0.75, True),
    "long60c": ("long", 0.6, True),
    "long75": ("long", 0.75, False),
    "long75c": ("long", 0.75, True),
    "long85c": ("long", 0.85, True),
}


def canvas(ratio: float) -> tuple[int, int]:
    """About 512 x 512 pixels in this shape, in steps the model likes."""
    return tuple(max(320, round(512 * side / 64) * 64) for side in (ratio**0.5, ratio**-0.5))


def load():
    text = LatentConsistencyModelPipeline.from_pretrained(
        ROOT / "models/lcm-dreamshaper-v7", torch_dtype=torch.float16, safety_checker=None, requires_safety_checker=False
    ).to("mps")
    text.set_progress_bar_config(disable=True)
    image = LatentConsistencyModelImg2ImgPipeline(**text.components, requires_safety_checker=False)
    image.set_progress_bar_config(disable=True)
    return text, image


def packed(job: tuple[str, str, int]) -> bytes:
    path, caption, number = job
    return pack(Image.open(path).convert("RGB"), caption, CaptionCodec(), number=number)


def main() -> None:
    folder = ROOT / "data" / sys.argv[1]
    out = OUT / sys.argv[1]
    out.mkdir(parents=True, exist_ok=True)
    captions = json.loads((folder / "captions.json").read_text())
    chosen = json.loads((folder / "chosen.json").read_text())
    jobs = [(str(ROOT / "data/photos" / item["photo"]), captions[item["photo"]][style], number)
            for number, item in enumerate(chosen, 1) for style in ("short", "long")]
    with ProcessPoolExecutor(8) as pool:
        packets = list(pool.map(packed, jobs))
    codec, (text, image) = CaptionCodec(), load()
    results = []
    for i, item in enumerate(chosen):
        photo = Image.open(jobs[2 * i][0]).convert("RGB")
        got = {style: unpack(packets[2 * i + j], codec) for j, style in enumerate(("short", "long"))}
        size = canvas(got["long"].ratio)
        blurred = {style: thumb.enlarge(picture.preview, size) for style, picture in got.items()}
        pictures, drawn = {"blur": blurred["long"]}, {}
        for key, (style, strength, colours) in VARIANTS.items():
            if (style, strength) not in drawn:
                options = {"width": size[0], "height": size[1]} if strength is None else {"image": blurred[style], "strength": strength}
                drawn[style, strength] = (image if strength else text)(
                    got[style].caption + STYLE, num_inference_steps=STEPS, guidance_scale=8.0,
                    generator=torch.Generator("cpu").manual_seed(got[style].seed), **options).images[0]
            picture = drawn[style, strength]
            pictures[key] = thumb.restore_colours(picture, blurred[style]) if colours else picture
        others = [Image.open(ROOT / "data/photos" / other).convert("RGB") for other in item["alike"]]
        for key, picture in {"original": photo, **{f"other{j}": o for j, o in enumerate(others)}, **pictures}.items():
            picture.save(out / f"{item['name']}-{key}.jpg", quality=90)
        # A machine's version of the blind test: does the picture look most like its own original?
        vectors = clip_vectors([photo, *others, *pictures.values()])
        scores = vectors[4:] @ vectors[:4].T
        results.append({"name": item["name"], "bytes": len(packets[2 * i + 1]), "caption_bytes": packets[2 * i + 1][11],
                        "caption": got["long"].caption, "hits": {k: bool(r.argmax() == 0) for k, r in zip(pictures, scores)},
                        "close": {k: round(float(r[0]), 3) for k, r in zip(pictures, scores)}})
    (out / "results.json").write_text(json.dumps(results, indent=1))
    print("largest packet", max(map(len, packets)), "B, long captions", [r["caption_bytes"] for r in results], "B")
    for key in results[0]["hits"]:
        print(f"{key:9} recognised {sum(r['hits'][key] for r in results)}/{len(results)}",
              f"closeness {sum(r['close'][key] for r in results) / len(results):.3f}")


if __name__ == "__main__":
    main()
