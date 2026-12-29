# 0008 — Adding a channel is the only change to the radio

**Status:** accepted (owner, 2026-12-29)
**Date:** 2026-12-29

## Context

The owner wants to create channels in the app. A mistake here could wipe channels, and with them the keys, that
exist nowhere else.

## Decision

- `ChannelWriter` reads all eight slots, saves a copy, writes one empty slot, then reads all eight again. If another
  slot changed, it puts everything back. The answer to the write itself isn't trusted: it can get lost.
- The SDK's `listChannels()` isn't used: it ends at the first empty slot, and radios do have gaps.
- A new channel gets a random 256-bit key. Weak or well-known keys are refused, also in invitations.
- An invitation is a standard Meshtastic "add" link, so the official app understands it. It carries name and key only.
- Copies (the last ten) hold keys, so they stay in the app's private folder.

## Consequences

- Creating takes about ten seconds: seventeen exchanges with the radio.
- No way yet to remove or rename a channel, to restore an old copy from the app, or to scan a QR code in the app.
