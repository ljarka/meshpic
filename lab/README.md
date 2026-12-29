# Lab

Can a person recognise a photo rebuilt from one 165-byte packet? Everything runs on a Mac, without a radio.

```bash
uv sync
uv run pytest
uv run python train_words.py            # only to rebuild meshpic_lab/words.json
uv run python pick_photos.py blind 77   # test photos and their look-alikes
uv run python captions.py blind         # needs Ollama with gemma4:e4b-mlx
uv run python generate.py blind         # pictures and scores in ../out/blind
uv run python page.py blind             # the blind test: ../out/test.html
```

Tune on the set `tune`, judge on `blind`: the two never share photos.

`data/annotations` holds the COCO 2017 annotations, `models/` holds
[LCM_Dreamshaper_v7](https://huggingface.co/SimianLuo/LCM_Dreamshaper_v7) (MIT) and
[CLIP ViT-B/32](https://huggingface.co/openai/clip-vit-base-patch32). Neither they nor any photo is in the repository.
`words.json` holds word statistics from the [COCO](https://cocodataset.org) training captions (CC BY 4.0).
