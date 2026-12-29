# :feature:radio — AGENTS.md

First run: welcome, find the radio, connect. Later: the radio tab, the one place for technical details.

| File | Purpose |
|---|---|
| `RadioNavigation.kt` | Public contract: `RadioRoute` + `NavGraphBuilder.radioScreen()` |
| `RadioScreen.kt` | `RadioScreen` (permissions, ViewModel) -> `RadioContent` (stateless, screenshot-tested) |
| `RadioViewModel.kt` | `RadioUiState`: permission -> searching -> connecting -> connected |
| `RadioPermissions.kt` | Which runtime permissions this Android version needs |

- Searching runs only while the screen is visible and no radio is connected.
- The connection outlives this screen (`RadioService` in `:app`); only "Disconnect" ends it.
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:radio
```
