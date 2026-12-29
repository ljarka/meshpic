# :core:codec — AGENTS.md

One picture in one radio packet: caption and blurred preview in at most 165 bytes. Plain Kotlin, no Android classes.

| File | Purpose |
|---|---|
| `PictureCodec.kt` | Public API: `PictureCodec.encode/decode`, packet header ([docs/PACKET.md](../../docs/PACKET.md)) |
| `CaptionCodec.kt` | Words as fractions of a byte, dictionary in `resources/meshpic/words-1.txt` |
| `Preview.kt` | The blurred picture (DCT), tables of the format |
| `RangeCoder.kt` | Integer arithmetic coder |

- The same format exists in Python in `lab/`. `LabCompatibilityTest` compares both; its vectors and the dictionary are
  written by `lab/export.py`, don't edit them by hand.
- Once pictures are sent for real, tables and the dictionary never change: a change means a new packet version.
- Packets come from strangers: `decode` returns null or a messy picture, it never throws.

```bash
./gradlew :core:codec:testDebugUnitTest
```
