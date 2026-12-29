# :core:database — AGENTS.md

Message history on the phone: Room behind `MessageStore` from `:core:model`.

| File | Purpose |
|---|---|
| `MeshpicDatabase.kt` | Table, queries, database |
| `RoomMessageStore.kt` | Room -> app models; closes messages left "sending" by a killed app |
| `DatabaseModule.kt` | Hilt binding |

- A message is recognised by sender + packet id, so a repeated delivery is stored once.
- Order is arrival order: radio clocks can't be trusted.
- `channelId` is a one-way hash. Never store a channel key here.
- Every schema change needs a new version and a migration; schemas are committed in `schemas/`.

```bash
./scripts/verify.sh :core:database
```
