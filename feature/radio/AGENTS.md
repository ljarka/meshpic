# :feature:radio — AGENTS.md

Find a radio over Bluetooth, connect, show its channels and the nodes it heard. Read only.

| File | Purpose |
|---|---|
| `RadioNavigation.kt` | Public contract: `RadioRoute` + `NavGraphBuilder.radioScreen()` |
| `RadioScreen.kt` | `RadioScreen` (permissions, ViewModel) -> `RadioContent` (stateless, screenshot-tested) |
| `RadioViewModel.kt` | `RadioUiState`: permission -> searching -> connecting -> connected |
| `RadioPermissions.kt` | Which runtime permissions this Android version needs |

- Searching runs only while the screen is visible and no radio is connected.
- Leaving the app for good disconnects, so another app can use the radio.
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:radio
```
