# :core:radio — AGENTS.md

The only module that knows the Meshtastic SDK. The rest of the app sees `RadioRepository` from `:core:model`.
Why: [ADR 0006](../../docs/decisions/0006-meshtastic-sdk.md).

| File | Purpose |
|---|---|
| `MeshtasticRadioRepository.kt` | Scan, one connection at a time, SDK state -> `RadioState` |
| `RadioMapping.kt` | SDK types -> app models. Channel keys stop here |
| `ChannelWriter.kt`, `ChannelBackup.kt`, `Invite.kt` | Adding a channel safely; invitations |
| `RadioModule.kt` | Hilt binding, Bluetooth transport |
| `UsbRadioCheck.kt` (test) | The same repository against a real radio on USB, on request |

- **The only change to the radio is adding a channel** (`ChannelWriter`): read all slots, copy, write one empty
  slot, read all again, put everything back if anything else changed. The SDK's clock sync on connect is a write, so it is off.
- Never put a channel key in a model, log or exception message.
- A secondary channel without a key uses the primary channel's key.
- No foreground service yet: Android may drop the link when the app is in the background.
- The SDK is pre-1.0: pin the version, read its changelog before an upgrade, run `UsbRadioCheck` after it.
- `nodeMap().first()` is always empty (SDK 0.11): use `nodeSnapshot()` for a single look.
- A direct message goes out only encrypted for that person; without a known key it is not sent.
