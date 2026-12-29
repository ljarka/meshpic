"""Integer arithmetic coder. Only integers, so Kotlin can reproduce every bit."""

FULL = 1 << 32
HALF = FULL >> 1
QUARTER = FULL >> 2
MAX_TOTAL = 1 << 16


class Encoder:
    def __init__(self) -> None:
        self.low, self.high, self.pending = 0, FULL - 1, 0
        self.bits: list[int] = []

    def _emit(self, bit: int) -> None:
        self.bits.append(bit)
        self.bits.extend([1 - bit] * self.pending)
        self.pending = 0

    def encode(self, start: int, size: int, total: int) -> None:
        """Encodes the symbol that owns [start, start + size) out of total."""
        assert 0 < size and start + size <= total <= MAX_TOTAL
        span = self.high - self.low + 1
        self.high = self.low + span * (start + size) // total - 1
        self.low += span * start // total
        while True:
            if self.high < HALF:
                self._emit(0)
            elif self.low >= HALF:
                self._emit(1)
                self.low -= HALF
                self.high -= HALF
            elif self.low >= QUARTER and self.high < 3 * QUARTER:
                self.pending += 1
                self.low -= QUARTER
                self.high -= QUARTER
            else:
                return
            self.low *= 2
            self.high = self.high * 2 + 1

    def finish(self) -> bytes:
        """The decoder reads zeros past the end, so trailing zero bytes are left out."""
        self.pending += 1
        self._emit(0 if self.low < QUARTER else 1)
        bits = self.bits + [0] * (-len(self.bits) % 8)
        data = bytes(int("".join(map(str, bits[i : i + 8])), 2) for i in range(0, len(bits), 8))
        return data.rstrip(b"\0")


class Decoder:
    def __init__(self, data: bytes) -> None:
        self.data, self.position = data, 0
        self.low, self.high, self.code = 0, FULL - 1, 0
        for _ in range(32):
            self.code = self.code * 2 + self._bit()

    def _bit(self) -> int:
        byte, bit = divmod(self.position, 8)
        self.position += 1
        return (self.data[byte] >> (7 - bit)) & 1 if byte < len(self.data) else 0

    def target(self, total: int) -> int:
        """A number inside the next symbol's range. Call [consume] with that range afterwards."""
        span = self.high - self.low + 1
        return ((self.code - self.low + 1) * total - 1) // span

    def consume(self, start: int, size: int, total: int) -> None:
        span = self.high - self.low + 1
        self.high = self.low + span * (start + size) // total - 1
        self.low += span * start // total
        while True:
            if self.high < HALF:
                pass
            elif self.low >= HALF:
                self.low -= HALF
                self.high -= HALF
                self.code -= HALF
            elif self.low >= QUARTER and self.high < 3 * QUARTER:
                self.low -= QUARTER
                self.high -= QUARTER
                self.code -= QUARTER
            else:
                return
            self.low *= 2
            self.high = self.high * 2 + 1
            self.code = self.code * 2 + self._bit()
