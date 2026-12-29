"""Captions as a few dozen bytes: words cost less the more expected they are after the previous word."""

import json
import re
from bisect import bisect_right
from collections import Counter, defaultdict
from functools import cached_property
from itertools import accumulate
from pathlib import Path

from .rangecoder import Decoder, Encoder

END, ESCAPE = "<end>", "<esc>"
LETTERS = "etaoinsrhldcumfpgwybvkxjqz0123456789'-"
VOCABULARY = 8000
FOLLOWERS = 48
MISS = "<miss>"
DEFAULT_PATH = Path(__file__).parent / "words.json"


def normalise(text: str) -> list[str]:
    """Lower case words and commas; the only thing encoding loses."""
    return re.findall(r"[a-z0-9]+(?:['-][a-z0-9]+)*|,", text.lower())


class Table:
    """Symbols with integer frequencies."""

    def __init__(self, items: list[tuple[str, int]]) -> None:
        self.symbols = [symbol for symbol, _ in items]
        self.sizes = [size for _, size in items]
        self.starts = [0, *accumulate(self.sizes)]
        self.index = {symbol: i for i, symbol in enumerate(self.symbols)}

    def encode(self, encoder: Encoder, symbol: str) -> None:
        i = self.index[symbol]
        encoder.encode(self.starts[i], self.sizes[i], self.starts[-1])

    def decode(self, decoder: Decoder) -> str:
        i = bisect_right(self.starts, decoder.target(self.starts[-1])) - 1
        decoder.consume(self.starts[i], self.sizes[i], self.starts[-1])
        return self.symbols[i]


def scaled(counts: list[tuple[str, int]], total: int) -> list[tuple[str, int]]:
    """Frequencies of at least 1 that add up to no more than about [total]."""
    room, sum_counts = total - len(counts), sum(count for _, count in counts)
    return [(symbol, 1 + count * room // sum_counts) for symbol, count in counts]


def train(captions: list[str]) -> dict:
    words: Counter[str] = Counter()
    after: defaultdict[str, Counter[str]] = defaultdict(Counter)
    for caption in captions:
        previous = END
        for word in [*normalise(caption), END]:
            words[word] += 1
            after[previous][word] += 1
            previous = word
    known = dict(words.most_common(VOCABULARY))
    known[ESCAPE] = sum(words.values()) // 200
    followers = {}
    for previous in known:
        total = after[previous].total()
        # Rare words say little about what comes next.
        best = [(word, n) for word, n in after[previous].most_common(FOLLOWERS) if word in known and n > 3]
        if total >= 50 and best:
            miss = max(total - sum(n for _, n in best), total // 20)
            followers[previous] = scaled([(MISS, miss), *best], 4096)
    return {"version": 1, "words": scaled(sorted(known.items(), key=lambda x: -x[1]), 65000), "followers": followers}


class CaptionCodec:
    def __init__(self, path: Path = DEFAULT_PATH) -> None:
        model = json.loads(path.read_text())
        self.words = Table(model["words"])
        self.followers = {word: Table(items) for word, items in model["followers"].items()}

    @cached_property
    def letters(self) -> Table:
        return Table([(letter, 1) for letter in [END, *LETTERS]])

    def encode(self, text: str) -> bytes:
        encoder, previous = Encoder(), END
        for word in [*normalise(text), END]:
            table = self.followers.get(previous)
            if table and word in table.index:
                table.encode(encoder, word)
            else:
                if table:
                    table.encode(encoder, MISS)
                if word in self.words.index:
                    self.words.encode(encoder, word)
                else:
                    self.words.encode(encoder, ESCAPE)
                    for letter in [*word, END]:
                        self.letters.encode(encoder, letter)
            previous = word
        return encoder.finish()

    def decode(self, data: bytes, max_words: int = 80) -> str:
        """Never fails: damaged data gives nonsense words, up to [max_words]."""
        decoder, previous, words = Decoder(data), END, []
        while len(words) < max_words:
            table = self.followers.get(previous)
            word = table.decode(decoder) if table else MISS
            if word == MISS:
                word = self.words.decode(decoder)
            if word == ESCAPE:
                letters = []
                while len(letters) < 40 and (letter := self.letters.decode(decoder)) != END:
                    letters.append(letter)
                word = "".join(letters)
            if word == END:
                break
            words.append(word)
            previous = word
        return " ".join(words).replace(" ,", ",")

    def encode_within(self, text: str, limit: int) -> bytes:
        """Drops words from the end until it fits."""
        words = normalise(text)
        while len(data := self.encode(" ".join(words))) > limit:
            words.pop()
        return data
