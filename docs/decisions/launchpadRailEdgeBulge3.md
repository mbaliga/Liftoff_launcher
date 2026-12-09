# launchpadRailEdgeBulge3 (wave 86): the top icons in the notifications rail were getting cropped

Source: owner device screenshot (a real phone, not the sandbox's SVG render) showing the top icon(s) in
`LaunchpadRail` visibly clipped by the bulge curve.

## What was wrong

Wave 84 (`launchpadRailEdgeBulge2.md`) deepened `EdgeBulgeShape(flare = 32f, corner = 18f)` to 50dp of curve
`reach` and applied it via `.clip(EdgeBulgeShape(...)).background(Color(0xE60B0D14))` on the rail's own `Column`.
`.clip()` doesn't just mask the background fill - it clips every child drawn inside that `Column`, icons included.
The rail's first/last icon sits only ~10dp from each end, well inside the curve's 50dp-deep tapering tips, so the
clip chopped the top (and bottom) icon's own pixels, not just the decorative background around it. Wave 84's own
"Not done" section had flagged exactly this gap - the tuning was verified against the bare spline shape, never
against "the real icon/badge content inside it" on a real device.

## Decision

The bulge is decorative framing around the rail, not a mask on the rail's content - draw it as a background shape
instead of a clip:

```kotlin
// Launchpad.kt, LaunchpadRail
// was: .clip(EdgeBulgeShape(flare = 32f, corner = 18f)).background(Color(0xE60B0D14))
.background(Color(0xE60B0D14), EdgeBulgeShape(flare = 32f, corner = 18f))
```

`Modifier.background(color, shape)` paints the shape-filled background without clipping children, so the icon
`Column`'s own content now draws at full size regardless of how deep the bulge's tips taper. The shape and its
`flare`/`corner` values are unchanged from wave 84 - this only changes how the shape is applied, not its geometry.

## Verification

New test `LaunchpadRailShapeWiringTest.W86_theBulgeIsABackgroundNotAClipOnTheIconContent`
(`feature-launchpad/src/test/kotlin/com/bos/sphere/ui/`), a source-text assertion that `LaunchpadRail`'s body does
NOT contain `.clip(EdgeBulgeShape` and DOES contain `Color(0xE60B0D14), EdgeBulgeShape(flare = 32f, corner = 18f)`.
Wave 84's own test (`W84_theRailUsesTheDeeperBulgeAndNearOpaqueFill`) still passes unchanged - it only checks for
the flare/corner/color values, not how the shape is applied.

Revert-and-confirm, run from this session:
1. With the fix: `:feature-launchpad:testDebugUnitTest --tests "com.bos.sphere.ui.LaunchpadRailShapeWiringTest"` -> **BUILD SUCCESSFUL**.
2. Reverted only the production line (back to `.clip(EdgeBulgeShape(...)).background(Color(0xE60B0D14))`, test kept) -> **FAILED**, at the new test's `.clip(EdgeBulgeShape` assertion, as expected.
3. Restored the fix -> **BUILD SUCCESSFUL** again.
4. Full `:feature-launchpad:testDebugUnitTest` suite with the fix in place -> **BUILD SUCCESSFUL**.

## Not done

- **Still no real on-device confirmation that this specific fix looks right** - this corrects the mechanism
  (clip vs. background) that caused the reported crop, verified by source-text assertion and a logical read of how
  `Modifier.clip`/`background` differ, but the only way to be certain the icons no longer clip on the owner's real
  device is another on-device check.
- The notch and waiting indicator's own uses of `EdgeBulgeShape` were not audited for the same clip-vs-background
  mistake - they use a shallower `flare`/`corner` (10f/6f) with far more clearance before any content, so they're
  less likely to be affected, but this wasn't checked line-by-line.
