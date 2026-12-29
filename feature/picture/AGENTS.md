# :feature:picture — AGENTS.md

Take or choose a photo, describe it and see what the other person will get (docs/PLAN.md, T-215). Nothing is sent yet.

| File | Purpose |
|---|---|
| `PictureNavigation.kt` | Public contract: `PictureRoute`, `pictureScreen(...)` |
| `PictureScreen.kt` | `PictureScreen` (camera and gallery) → `PictureContent` (stateless, screenshot-tested) |
| `PictureViewModel.kt` | Packs the photo and unpacks it again, so the preview is what really arrives |
| `PhotoLoader.kt` | Reads a photo upright and small; the camera's file provider |

- No permissions: the system photo picker and the phone's own camera app are used. Declaring `CAMERA` in the manifest
  would break the second one until the person grants it.
- The camera's photo lives in the cache only until it is loaded. Never log or keep photos.
- Uses `:core:codec`; never depends on another feature. Texts in `values` and `values-pl`: change both.

```bash
./scripts/verify.sh :feature:picture
```
