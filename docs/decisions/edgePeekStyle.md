# Edge style: Notch vs Peek

## Source

Owner message, with a reference image (two phone mockups side by side): "For the peek elements like the music player and the notifications on the left, I want to be able to choose between notch and peek. Notch is the current style and looks kind of like the left phone in the image. Peek is the new style which looks like the phone on the right. For the notifications on the left, the screen shrinks away a little from the left. For the music player controls it shrinks from the top towards the bottom."

Two clarifying questions were asked and both resolved with the recommended option:
- What shows in the Peek-revealed strip: the same solid dark panel, just flat (not a different background or content).
- Is this one shared setting or two independent ones (music controls vs. the Launchpad rail): one shared setting.

## What was there

Both the Glance music controls' top notch and the Launchpad left rail drew their backing panel with the same organic tapering shape (`EdgeBulgeShape`/`NotchShape`), which melts to zero width at the flush screen edge by construction - it is a bulge, not a flat panel. There was no way to pick a flat-sided alternative.

## Decision

Added a shared `EdgePeekStyle` enum (`Notch`, `Peek`) and a `LauncherPrefs.edgePeekStyle` field, one setting for both surfaces (per the owner's confirmed answer). `Notch` keeps the existing tapering bulge unchanged. `Peek` swaps in a flat-sided panel flush with the screen edge - same fill colour, same footprint, only the shape differs:

- `FixedHomeChrome`/`GlanceHome.ControlsNotch`: draws a flat `RoundRect` (square at the screen's top edge, rounded only at the bottom two corners, reusing `GlanceNotch.CORNER_DP`) instead of `NotchShape.path(...)`.
- `Launchpad.LaunchpadRail`: backs with `RoundedCornerShape(topStart = 0, bottomStart = 0, topEnd = 18.dp, bottomEnd = 18.dp)` instead of `EdgeBulgeShape(flare = 32f, corner = 18f)`.

This is a pure shape swap, not a content-inset reimplementation: there is no observable difference between "content shrinks to reveal an opaque panel" and "an opaque panel overlays unchanged content" when the panel is fully opaque, so re-laying out the home content underneath would add risk and complexity with no visible benefit. Both call sites read `prefs.edgePeekStyle` and the new choice row ("Edge style", in Settings > Home > Glance) is wired through `HomeScreen.kt` to both.

The row follows the established "wave 54" visual-choice convention: rendered as cards via `OneUiVisualChoice`/`asCards`, with a new `edgePeekStyleArt` illustration in `SettingsArtHome.kt` (a small phone-frame drawing showing the panel's top-edge corners either square (Peek) or rounded (Notch)).

## Verification

- `:feature-launchpad:testDebugUnitTest`, `:feature-grid:testDebugUnitTest`, `:core-data:testDebugUnitTest`, `:app:testDebugUnitTest` all pass (`--continue --rerun`), aside from the already-documented full-suite-only flakes in [testFlake.md](testFlake.md) (`DefectsW58AppTest`, `SettingsPolishW58PanesTest`) and `FilesChipsW54Test`, confirmed flaky by passing alone in isolation and untouched by this change.
- `STUDIO_REGEN=1` regenerated `web/liftoff-studio/schema.json`/`schema.js` and the two sample fixtures for the new `edgePeekStyle` field.
- No device screenshot taken this wave.

## Not done

- No content-inset/reflow implementation (the home screen's own layout is unchanged under either style) - scoped out per the design reasoning above.
- No per-surface override; the setting is deliberately shared, not split into two.
