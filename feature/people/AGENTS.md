# :feature:people — AGENTS.md

Everybody the radio has heard. Tap somebody to write to them.

| File | Purpose |
|---|---|
| `PeopleNavigation.kt` | Public contract: `PeopleRoute` + `peopleScreen(onOpen)` |
| `PeopleScreen.kt` | `PeopleScreen` -> `PeopleContent` (stateless, screenshot-tested) |
| `PeopleViewModel.kt` | Nodes of the connected radio -> `PeopleUiState` |

- Only `canReceiveDirect` people can be tapped: without a known key a message couldn't be private.
- Say "person" and "through 2 radios", not "node" and "hops".
- Texts in English (`values`) and Polish (`values-pl`): change both.

```bash
./scripts/verify.sh :feature:people
```
