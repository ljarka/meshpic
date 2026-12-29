# 0007 — A messenger first, a radio tool second

**Status:** accepted (owner, 2026-12-29)
**Date:** 2026-12-29

## Context

The owner wants an app friendlier than the official one, which reads like a tool for hobbyists and programmers. The
radio also hands a message to one app only, so an app that sleeps or skips messages loses them.

## Decision

- The first screen is conversations. Technical details (slots, keys, radio software) live only in the Radio tab.
- Every conversation says who can read it. No "nodes", "hops" or "dBm" outside the Radio tab.
- A direct message is sent only encrypted with the recipient's key; otherwise it isn't sent.
- `RadioService`, a `connectedDevice` foreground service, lives exactly as long as the connection.
- Private conversations notify. Open channels only count unread messages.
- The app connects to the last radio by itself, unless the owner pressed "Disconnect".

## Consequences

- A permanent notification while connected, and some battery use.
- "Picked up by another radio" is all the SDK tells; it can't confirm that a person got a direct message.
