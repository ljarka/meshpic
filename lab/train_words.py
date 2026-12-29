"""Builds meshpic_lab/words.json from COCO training captions (CC BY 4.0); the test photos aren't among them."""

import json
from pathlib import Path

from meshpic_lab.caption import DEFAULT_PATH, CaptionCodec, normalise, train

data = Path(__file__).parent / "data/annotations"
captions = [item["caption"] for item in json.loads((data / "captions_train2017.json").read_text())["annotations"]]
DEFAULT_PATH.write_text(json.dumps(train(captions), separators=(",", ":")))
codec = CaptionCodec()
test = [item["caption"] for item in json.loads((data / "captions_val2017.json").read_text())["annotations"]][:3000]
assert all(normalise(codec.decode(codec.encode(text))) == normalise(text) for text in test)
used, words = sum(len(codec.encode(text)) for text in test), sum(len(normalise(text)) for text in test)
print(f"{DEFAULT_PATH.stat().st_size // 1024} KB, {used / words:.2f} bytes a word on unseen captions")
