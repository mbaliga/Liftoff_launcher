# launchpadRailEdgeBulge4 (wave 87): icons still spilling past the black bulge, not clipped but unbacked

Source: owner device screenshot (a Glance/lock-screen view), hand-circled around the left-edge app icons, with no
accompanying text. Asked what should change; owner's exact answer: "The icons are spilling out of the black
background bulge- expand that shape."

## What was wrong

Wave 86 (`launchpadRailEdgeBulge3.md`) fixed the top icon getting *clipped* by switching the bulge from
`.clip(...).background(...)` to `.background(color, shape)`, so the icon's own pixels stopped being chopped off.
But that only stopped the clipping - it didn't address why the icon was that close to the tip in the first place.
`EdgeBulgeShape`'s spline (`FLARE_SPLINE` in `core-design/.../EdgeBulgeShape.kt`) is built to melt into the flush
screen edge, so its width is inherently near-zero right at the very top/bottom tip, growing to the shape's full
width `d` only once `reach` (here `flare + corner = 50dp`) is cleared. `LaunchpadRail`'s `Column` only had
`.padding(vertical = 10.dp)` before its first/last icon, so the first/last 38dp icon box (plus its unread badge,
anchored to the box's own top-right corner) sat almost entirely inside that 50dp taper - on a background that,
unclipped, simply wasn't wide enough yet to back it. The icon/badge rendered fine, just directly against the page
behind the rail instead of the black bulge, which is what read as "spilling out of the shape" in the screenshot.

Confirmed directly, not just by the spline math: rendered the real `LaunchpadRail` (not a standalone shape mock)
in a Robolectric screenshot test against a distinctive page-background color, then inspected cropped/zoomed PNG
output with Python/PIL. At `padding(vertical = 10.dp)`, the first and last icon's badge pixels sat on bare page
background with zero bulge-colored backing behind them, within the ~50dp taper from each tip.

## Decision

The shape's own geometry (`flare`/`corner`, hence the 50dp `reach`) is left unchanged - the spline has to melt to
zero width at a flush edge by construction, so "expand the shape" to fix content placed almost at the tip can't be
done by resizing the shape itself (width there stays near-zero regardless of the shape's overall size). Instead,
move the content: grow the rail's own padding so the first/last icon clears the taper before it starts, landing on
backdrop wide enough to cover it.

```kotlin
// Launchpad.kt, LaunchpadRail
// was: .padding(vertical = 10.dp)
.padding(vertical = 38.dp)
```

This satisfies the owner's instruction in effect - the usable area of the shape, relative to where icons actually
sit, is now wide enough to fully back them - without touching `EdgeBulgeShape(flare = 32f, corner = 18f)` itself,
which the notch and waiting-indicator uses of the same shape also rely on.

## Verification

Rendered the real `LaunchpadRail` in `LaunchpadRailEdgeBulgeW87ShotTest`
(`feature-launchpad/src/test/kotlin/com/bos/sphere/ui/`), against a distinctive page-background color, at both the
minimum (4 apps) and worst-case (6 apps, the rail's own `counts.take(6)` cap) item counts. Screenshots:
`build/screenshots/w87_rail_four_apps.png`, `w87_rail_six_apps_worst_case.png`.

With the fix (`padding(vertical = 38.dp)`), cropped/zoomed inspection of both screenshots shows clean black backing
behind the first and last icon/badge at both tips, at both item counts - only ordinary anti-aliasing remains at
extreme zoom on the last badge, not real spillage.

A pixel-exact "no page-background pixel inside the rail's own measured rect" assertion was tried and discarded: the
bulge tapers to zero width at its own tips by construction, so that assertion flags the shape's own geometry as a
false positive (background legitimately shows at the very tip corners regardless of the fix). `LaunchpadRailEdgeBulgeW87ShotTest`
is screenshot-only, read and judged rather than asserted on bounds - the same pattern `EdgeBulgeShapeShotW60Test`
already uses for this shape.

`grep` confirmed no existing test depended on the old `padding(vertical = 10.dp)` value or any height derived from
it. `:feature-launchpad:testDebugUnitTest` run with the fix in place: **BUILD SUCCESSFUL**.

## Not done

- No hard, automated assertion that icon/badge content never renders outside the bulge's silhouette - see above for
  why a naive pixel-rect check doesn't work here; a tighter per-row "content must be within the bulge's own x-span
  for that row" check was prototyped but produced false positives from ordinary curve anti-aliasing 1-2px from the
  shape's edge, and wasn't pursued further given the codebase's existing convention of screenshot review for this
  shape.
- Still no on-device confirmation from the owner that this specific padding change looks right on their real
  device - verified here by rendering and inspecting the production composable directly, not by another owner
  screenshot.
