"""Draws the pictures of a set on a phone, through the local interface of the Local Dream app.

Usage: adb forward tcp:18081 tcp:8081, then phone.py <set> npu|gpu [name...]
Only the blurred preview and the caption go to the phone, exactly what a radio packet would bring.
"""

import base64
import io
import json
import sys
import time
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image

from generate import OUT, ROOT, STYLE, canvas
from meshpic_lab import thumb
from meshpic_lab.caption import CaptionCodec
from meshpic_lab.packet import pack, unpack

URL = "http://127.0.0.1:18081/generate"
AVOID = "text, watermark, blurry, deformed, low quality"


def draw(blurred: Image.Image, prompt: str, seed: int, steps: int, opencl: bool, timeout: int = 280, **options) -> tuple[Image.Image, dict]:
    buffer = io.BytesIO()
    blurred.save(buffer, "PNG")
    body = {"prompt": prompt, "negative_prompt": AVOID, "steps": steps, "cfg": 7.0, "scheduler": "dpm", "seed": seed,
            "width": blurred.width, "height": blurred.height, "image": base64.b64encode(buffer.getvalue()).decode(),
            "denoise_strength": 0.75, "use_opencl": opencl, "output_format": "png", **options}
    request = urllib.request.Request(URL, json.dumps(body).encode(), {"Content-Type": "application/json"})
    start, times = time.time(), []
    with urllib.request.urlopen(request, timeout=timeout) as response:
        for line in response:
            if not line.startswith(b"data:"):
                continue
            event = json.loads(line[5:])
            if event["type"] == "progress":
                times.append(round(time.time() - start, 1))
            elif event["type"] == "complete":
                picture = Image.open(io.BytesIO(base64.b64decode(event["image"]))).convert("RGB")
                return picture, {"seconds": round(time.time() - start, 1), "steps_at": times}
            elif event["type"] == "error":
                raise RuntimeError(event["message"])
    raise RuntimeError("the phone closed the connection")


def draw_square(blurred: Image.Image, *args, side: int = 512, **options) -> tuple[Image.Image, dict]:
    """For NPU models, which only draw squares: the preview's edges are stretched out and cut off again."""
    scale = side / max(blurred.size)
    width, height = (round(length * scale) for length in blurred.size)
    left, top = (side - width) // 2, (side - height) // 2
    pixels = np.pad(np.asarray(blurred.resize((width, height))),
                    ((top, side - height - top), (left, side - width - left), (0, 0)), mode="edge")
    picture, info = draw(Image.fromarray(pixels), *args, **options)
    return picture.crop((left, top, left + width, top + height)), info


def received(name: str) -> tuple[Image.Image, str, int]:
    """What the receiver knows: the preview, the caption and the seed."""
    folder, set_name = ROOT / "data", sys.argv[1]
    chosen = json.loads((folder / set_name / "chosen.json").read_text())
    number, item = next((n, i) for n, i in enumerate(chosen, 1) if i["name"] == name)
    caption = json.loads((folder / set_name / "captions.json").read_text())[item["photo"]]["short"]
    codec = CaptionCodec()
    got = unpack(pack(Image.open(folder / "photos" / item["photo"]).convert("RGB"), caption, codec, number=number), codec)
    return thumb.enlarge(got.preview, canvas(got.ratio)), got.caption + STYLE, got.seed


if __name__ == "__main__":
    kind, names = sys.argv[2], sys.argv[3:]
    for name in names or [i["name"] for i in json.loads((ROOT / "data" / sys.argv[1] / "chosen.json").read_text())]:
        blurred, prompt, seed = received(name)
        if kind == "npu":
            picture, info = draw_square(blurred, prompt, seed, steps=20, opencl=False)
        else:
            picture, info = draw(blurred, prompt, seed, steps=10, opencl=True)
        thumb.restore_colours(picture, blurred.resize(picture.size)).save(OUT / sys.argv[1] / f"{name}-{kind}.jpg", quality=90)
        print(name, picture.size, info["seconds"], "s, steps at", info["steps_at"][:2], info["steps_at"][-2:], flush=True)
