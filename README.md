# Meshpic

**Pictures over a LoRa mesh, one packet at a time. No internet, no phone network.**

Meshpic is an Android client for [Meshtastic](https://meshtastic.org) radios with one unusual goal: sending a
picture in a single packet of up to 165 bytes.

```
photo -> short caption + tiny blurred preview -> 1 LoRa packet -> on-device AI on the other phone -> illustration
```

The receiver doesn't get your photo but an AI's idea of it, and the app will always say so.

## Status: early

| Works | Planned |
|---|---|
| Find and connect to a radio over Bluetooth | |
| Creating private channels and inviting with a QR code or link | Scanning an invitation in the app |
| Taking or choosing a photo and seeing what 165 bytes of it look like | Sending it, and AI that redraws it |
| Text messages on channels, kept on the phone | Pictures, with AI models downloaded after install |
| Private messages to one person, always encrypted | |
| Receiving in the background, with notifications | |
| Who is around, battery, radio software | |

The only thing the app changes on the radio is adding a channel you create or join: it uses an empty slot and checks
that the others are untouched. A radio talks to one Bluetooth app at a time, so
disconnect it in the official app first.

## Build

JDK 21 and the Android SDK.

```bash
./gradlew :app:installDebug
./scripts/verify.sh        # everything CI checks
```

Read a radio plugged into the computer with the app's own code, without changing it:

```bash
MESHPIC_USB_RADIO=/dev/cu.usbmodemXXXX ./gradlew :core:radio:testDebugUnitTest --tests '*UsbRadioCheck' -i
```

Working on the code: start with [AGENTS.md](AGENTS.md). The product plan is in Polish:
[SPEC](docs/SPEC.md), [packet format](docs/PACKET.md), [plan](docs/PLAN.md).

## License

[GPL-3.0-or-later](LICENSE), like the [Meshtastic SDK](https://github.com/meshtastic/meshtastic-sdk) it uses.
Meshpic is an independent project, not affiliated with or endorsed by Meshtastic.
