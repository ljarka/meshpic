# 0006 — Meshtastic SDK, GPL-3.0

**Status:** accepted (owner, 2026-12-29)
**Date:** 2026-12-29

## Context

The app has to talk to a Meshtastic radio: find it, read and create channels, send its own binary data. The official
app removed its interface for other apps in June 2026, so going through it isn't possible. The owner's radio already
hears a busy Meshtastic network; MeshCore, considered first, can't hear it.

## Decision

- Use the official Kotlin SDK (`org.meshtastic:sdk-core`, `sdk-transport-ble`), pinned, only in `:core:radio`.
- The SDK is GPL-3.0-or-later, so Meshpic is too, and its repository is public.
- Read only until the owner approves the first write (creating a channel).

## Consequences

- No protocol code of our own: handshake, acknowledgements and retries come from the SDK.
- The SDK is pre-1.0 and changes often. The adapter keeps that away from the rest of the app.
- One Bluetooth app per radio: the official app has to disconnect first.
