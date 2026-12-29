# :feature:channels — AGENTS.md

Start a private channel, invite people with a QR code or link, join with an invitation.

| File | Purpose |
|---|---|
| `ChannelsNavigation.kt` | Public contract: `AddChannelRoute`, `InviteRoute`, `channelsScreens(...)` |
| `AddChannelScreen.kt`, `AddChannelViewModel.kt` | Create or join |
| `InviteScreen.kt`, `InviteViewModel.kt` | QR code and sharing |

- An invitation contains the channel's key: never log it, never put it in a snapshot of a real channel.
- All writing to the radio is in `:core:radio` (`ChannelWriter`), behind `ChannelManager`.
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:channels
```
