"""Where a person would draw lines in a photo: an HED network trained on outlines drawn by people."""

from functools import lru_cache
from pathlib import Path

import cv2
import numpy as np
import torch
from PIL import Image
from torch import nn

WEIGHTS = Path(__file__).parent / "models/hed/ControlNetHED.pth"


class Block(nn.Module):
    def __init__(self, inputs: int, outputs: int, layers: int) -> None:
        super().__init__()
        self.convs = nn.Sequential(*(nn.Conv2d(inputs if i == 0 else outputs, outputs, 3, padding=1) for i in range(layers)))
        self.projection = nn.Conv2d(outputs, 1, 1)

    def forward(self, x: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
        for conv in self.convs:
            x = torch.relu(conv(x))
        return x, self.projection(x)


class Hed(nn.Module):
    def __init__(self) -> None:
        super().__init__()
        self.norm = nn.Parameter(torch.zeros(1, 3, 1, 1))
        for i, sizes in enumerate(((3, 64, 2), (64, 128, 2), (128, 256, 3), (256, 512, 3), (512, 512, 3)), 1):
            setattr(self, f"block{i}", Block(*sizes))

    def forward(self, x: torch.Tensor) -> list[torch.Tensor]:
        x, maps = x - self.norm, []
        for i in range(1, 6):
            x, line = getattr(self, f"block{i}")(x if i == 1 else torch.max_pool2d(x, 2))
            maps.append(line)
        return maps


@lru_cache
def network() -> Hed:
    net = Hed()
    net.load_state_dict(torch.load(WEIGHTS, map_location="cpu", weights_only=True))
    return net.eval()


def line_map(image: Image.Image, width: int, height: int) -> np.ndarray:
    """0 to 1 for every cell; the deeper layers count more, because they see objects and not textures."""
    scale = 384 / max(image.size)
    small = image.convert("RGB").resize([max(32, round(side * scale)) for side in image.size], Image.Resampling.LANCZOS)
    with torch.no_grad():
        maps = network()(torch.from_numpy(np.asarray(small, dtype=np.float32).copy()).permute(2, 0, 1)[None])
    layers = [cv2.resize(m[0, 0].numpy(), (width, height), interpolation=cv2.INTER_AREA) for m in maps]
    return 1 / (1 + np.exp(-np.average(layers, axis=0, weights=[0.3, 0.7, 1.2, 1.5, 1.3])))
