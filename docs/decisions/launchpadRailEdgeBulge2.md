# launchpadRailEdgeBulge2 (wave 84): the left notifications rail still read as a rounded rectangle, not a bulbous pill

Source: owner screenshot (three iOS-style side-switch / action-button mockups - a volume slider, a "SILENT" toggle, a
"WORK" profile picker - each drawn as a dark capsule melting out of the device's flat edge), with the note: "The
notification panel on the side should look like this, like it has grown out of the edge of the phone."

## What was wrong / identifying the target

"The notification panel on the side" is `LaunchpadRail` (`Launchpad.kt`), the same left-edge rail
`launchpadRailEdgeBulge.md` (wave 69) already moved onto `EdgeBulgeShape` - the melts-into-the-edge spline the top
notch and the Launchpad waiting indicator use. Wave 69's values (`flare = 14f, corner = 8f`, 22dp total reach) were
tuned against the old plain-rounded-corner shape it replaced, not against this reference: with only 22dp of reach
into a rail that can run 58dp (1 icon) to 298dp (6 icons) tall, the curve only softens the very top and bottom
corners, and the rail reads as a tall rounded rectangle with a subtle flare - not the reference's pronounced,
almost-fully-curved capsule.

To tune this without guessing blind (no device in this sandbox, and `EdgeBulgeShape`'s own spline has no
closed-form "how round does this look" parameter), the exact `FLARE_SPLINE` control-point math was ported to JS/SVG
and rendered at the rail's real width (44dp) and its real height range (1-6 icons -> 58-298dp), at several
flare/corner candidates, screenshotted via Playwright and compared side by side against the reference image. `flare
= 32f, corner = 18f` (50dp reach) was the best match across that whole range: pronounced and pill-like for a short
rail (1-3 icons, where the reference's own panels sit), while still settling into a clean stadium shape rather than
a pointed wedge for a long one (5-6 icons). The reference's capsule also reads as solid, not translucent - the
rail's existing `Color(0xB30B0D14)` (70% alpha) was visibly more see-through than the reference, so the fill was
also bumped to `Color(0xE60B0D14)` (90% alpha).

## Decision

```kotlin
// Launchpad.kt, LaunchpadRail
.clip(EdgeBulgeShape(flare = 32f, corner = 18f)) // was flare = 14f, corner = 8f
.background(Color(0xE60B0D14)) // was Color(0xB30B0D14)
```

Same shape mechanism as wave 69 (still `EdgeBulgeShape`, still shared with the notch and waiting indicator's spline),
just deeper reach and a less translucent fill - no new shape code.

## Verification

New test `LaunchpadRailShapeWiringTest.W84_theRailUsesTheDeeperBulgeAndNearOpaqueFill`
(`feature-launchpad/src/test/kotlin/com/bos/sphere/ui/`), a source-text assertion (no shot-test infrastructure
exists for this rail, per wave 69's own "Not done" note) that `LaunchpadRail`'s body contains the new
`EdgeBulgeShape(flare = 32f, corner = 18f)` and `Color(0xE60B0D14)`.

Revert-and-confirm, run from this session:
1. With the change: `:feature-launchpad:testDebugUnitTest --tests "com.bos.sphere.ui.LaunchpadRailShapeWiringTest"` -> **BUILD SUCCESSFUL**.
2. Reverted only the production values (back to `flare = 14f, corner = 8f` / `Color(0xB30B0D14)`, test kept) -> **FAILED**, the new test's assertion.
3. Restored the change -> **BUILD SUCCESSFUL** again.

## Not done

- **No device verification of the actual rendered look.** This is tuned from an exact port of the real spline math
  rendered against the reference image at the rail's real dimensions - closer than a blind guess, but still not the
  real Compose clip path on a real screen, with the real wallpaper behind it, the real icon/badge content inside it,
  and the real animation (the rail has no enter/exit transition today, unlike the notch, so this is static).
- The top notch and the Launchpad waiting indicator (`flare = 10f, corner = 6f`) were left untouched - the owner's
  note named "the notifications panel on the side" specifically, not every edge-bulge user in the app. If the same
  treatment is wanted there too, that's a follow-up, not assumed here.
- The rail's 1-icon case (58dp tall) clamps `reach` to `min(flare+corner, height/2) = 29dp` rather than the full
  50dp asked for, so a single-icon rail is slightly less dramatic than the multi-icon renders compared against the
  reference - inherent to `EdgeBulgeShape`'s own self-intersection guard, not something this change could avoid.
