"""Describes the chosen photos with a local model in Ollama; usage: captions.py <set>."""

import base64
import json
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).parent
MODEL = "gemma4:e4b-mlx"
PROMPTS = {
    "short": (
        "Describe this photo so that an artist who can't see it could paint it. One plain English phrase, at most 28 words. "
        "Start with the main subject: how many, what kind, colour, pose. Then where it is in the frame, the surroundings, "
        "and the light. Use common words. Don't guess names, places or feelings. Only the phrase."
    ),
    "long": (
        "Describe this photo so that an artist who can't see it could paint it. Plain English, 35 to 45 words, no full stops, "
        "only commas. Start with the main subject: how many, what kind, exact colours, pose, which way it faces, how big "
        "it is in the frame. Then the other clearly visible things, each with its colour and place (left, right, behind, "
        "in front). Then the background and the light. Use common words. Don't guess names, places or feelings."
    ),
}


def describe(photo: Path, style: str, model: str = MODEL) -> str:
    body = {"model": model, "prompt": PROMPTS[style], "images": [base64.b64encode(photo.read_bytes()).decode()],
            "stream": False, "think": False, "options": {"temperature": 0, "num_predict": 200, "seed": 1}}
    request = urllib.request.Request("http://localhost:11434/api/generate", json.dumps(body).encode(),
                                     {"Content-Type": "application/json"})
    return json.loads(urllib.request.urlopen(request, timeout=120).read())["response"].strip()


if __name__ == "__main__":
    folder = ROOT / "data" / sys.argv[1]
    result = {}
    for item in json.loads((folder / "chosen.json").read_text()):
        result[item["photo"]] = {style: describe(ROOT / "data/photos" / item["photo"], style) for style in PROMPTS}
        print(item["name"], result[item["photo"]]["long"], file=sys.stderr)
    (folder / "captions.json").write_text(json.dumps(result, indent=1))
