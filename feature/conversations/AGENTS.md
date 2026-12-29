# :feature:conversations — AGENTS.md

The first screen: every conversation, private ones first, with the last message and what is unread.

| File | Purpose |
|---|---|
| `ConversationsNavigation.kt` | Public contract: `ConversationsRoute` + `conversationsScreen(onOpen)` |
| `ConversationsScreen.kt` | List, notification question; `ConversationsContent` is stateless and screenshot-tested |
| `ConversationsViewModel.kt` | `MessageStore` + connection -> `ConversationsUiState` |

- The list comes from the phone, so it works without a radio.
- No radio jargon here: the main public channel is "Everyone nearby". Details belong to `:feature:radio`.
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:conversations
```
