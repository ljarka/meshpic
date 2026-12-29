"""Blurred preview or a vector drawing? The same 165 bytes spent in different ways. Usage: compare_drawing.py <set>"""

import json
import sys
from concurrent.futures import ProcessPoolExecutor

import torch
from diffusers import ControlNetModel, StableDiffusionControlNetImg2ImgPipeline, StableDiffusionControlNetPipeline
from PIL import Image, ImageChops, ImageOps

from generate import OUT, ROOT, STEPS, STYLE, canvas, load
from meshpic_lab import drawing, thumb
from meshpic_lab.caption import CaptionCodec
from meshpic_lab.packet import HEADER, LIMIT, RATIOS
from pick_photos import clip_vectors
from sketch_lines import line_map

COLOUR_BYTES = 32
# The lines only lead the first part of the work, so that their bends aren't copied literally.
FOLLOW = {"controlnet_conditioning_scale": 0.8, "control_guidance_end": 0.5}
SHOWN = ["original", "blur-ai", "drawing", "drawing-ai", "both-ai", "both2-ai"]


def coded(job: tuple[str, str]) -> dict:
    """Every variant's bytes, after the header and the caption."""
    photo = Image.open(job[0]).convert("RGB")
    ratio = min(RATIOS, key=lambda r: abs(r / (photo.width / photo.height) - 1))
    words = CaptionCodec().encode(job[1])
    room = LIMIT - HEADER - len(words)
    colour = thumb.encode(photo, ratio, COLOUR_BYTES)
    lines = line_map(photo, *drawing.grid_size(ratio))
    return {"ratio": ratio, "words": words, "blur": thumb.encode(photo, ratio, room),
            "lines": drawing.trace(lines, room), "colour": colour,
            "fewer": drawing.trace(lines, room - len(colour) - 1)}


def main() -> None:
    folder, out = ROOT / "data" / sys.argv[1], OUT / sys.argv[1]
    chosen, captions = (json.loads((folder / f"{name}.json").read_text()) for name in ("chosen", "captions"))
    with ProcessPoolExecutor(8) as pool:
        packets = list(pool.map(coded, [(str(ROOT / "data/photos" / i["photo"]), captions[i["photo"]]["short"]) for i in chosen]))
    codec, (text, image) = CaptionCodec(), load()
    net = ControlNetModel.from_pretrained(ROOT / "models/scribble", variant="fp16", torch_dtype=torch.float16).to("mps")
    parts = {**text.components, "controlnet": net}
    follow = StableDiffusionControlNetPipeline(**parts, requires_safety_checker=False)
    follow_colour = StableDiffusionControlNetImg2ImgPipeline(**parts, requires_safety_checker=False)
    for pipe in (follow, follow_colour):
        pipe.set_progress_bar_config(disable=True)
    names, hits, close = SHOWN[1:], dict.fromkeys(SHOWN[1:], 0), dict.fromkeys(SHOWN[1:], 0.0)
    half = (len(chosen) + 1) // 2
    sheet = Image.new("RGB", (2 * len(SHOWN) * 210 + 20, half * 160), "white")
    for number, (item, packet) in enumerate(zip(chosen, packets), 1):
        photo = Image.open(ROOT / "data/photos" / item["photo"]).convert("RGB")
        ratio, prompt = packet["ratio"], codec.decode(packet["words"]) + STYLE
        size = canvas(ratio)
        blur, colour = (thumb.enlarge(thumb.decode(packet[key], ratio), size) for key in ("blur", "colour"))
        lines, fewer = (drawing.draw(drawing.decode(packet[key]), ratio, size, thickness=5) for key in ("lines", "fewer"))
        common = lambda: {"num_inference_steps": STEPS, "guidance_scale": 8.0,  # noqa: E731
                          "generator": torch.Generator("cpu").manual_seed(1 << 16 | number)}
        pictures = {
            "blur-ai": thumb.restore_colours(image(prompt, image=blur, strength=0.75, **common()).images[0], blur),
            "drawing": ImageOps.invert(lines),
            "drawing-ai": follow(prompt, image=lines, width=size[0], height=size[1], **FOLLOW, **common()).images[0],
            # Colours only moved onto the finished picture...
            "both-ai": thumb.restore_colours(follow(prompt, image=fewer, width=size[0], height=size[1], **FOLLOW, **common()).images[0], colour),
            # ...or already there when the model starts. This pipeline must not add guidance: the model has it built in.
            "both2-ai": thumb.restore_colours(follow_colour(prompt, image=colour, control_image=fewer, strength=0.85,
                                                          **FOLLOW, **{**common(), "guidance_scale": 1.0}).images[0], colour),
        }
        others = [Image.open(ROOT / "data/photos" / other).convert("RGB") for other in item["alike"]]
        vectors = clip_vectors([photo, *others, *pictures.values()])
        for name, row in zip(names, vectors[4:] @ vectors[:4].T):
            hits[name] += int(row.argmax() == 0)
            close[name] += float(row[0]) / len(chosen)
        for column, picture in enumerate([photo, *pictures.values()]):
            place = (((number - 1) // half) * (len(SHOWN) * 210 + 20) + column * 210, (number - 1) % half * 160)
            sheet.paste(ImageOps.pad(picture, (206, 156), color="white"), place)
        # What the receiver sees at once, before the model has drawn anything.
        pictures["preview"] = ImageChops.multiply(Image.blend(colour, Image.new("RGB", size, "white"), 0.35), ImageOps.invert(fewer))
        for name, picture in pictures.items():
            picture.save(out / f"{item['name']}-d-{name}.jpg", quality=90)
    sheet.save(OUT / f"drawing-{sys.argv[1]}.jpg", quality=90)
    for name in names:
        print(f"{name:9} recognised {hits[name]}/{len(chosen)} closeness {close[name]:.3f}")


if __name__ == "__main__":
    main()
