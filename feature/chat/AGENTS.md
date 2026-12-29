# :feature:chat — AGENTS.md

Text messages of one channel: history, sending, what happened to each message.

| File | Purpose |
|---|---|
| `ChatNavigation.kt` | Public contract: `ChatRoute(channelId, channelName)` + `chatScreen(onBack)` |
| `ChatScreen.kt` | `ChatScreen` -> `ChatContent` (stateless, screenshot-tested) |
| `ChatViewModel.kt` | History from `MessageStore`, sending through `RadioRepository` |

- Sending is on only while the connected radio has this very channel (same name and key).
- "Not confirmed" isn't "not sent": the text went out, but no other radio was heard passing it on.
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:chat
```
