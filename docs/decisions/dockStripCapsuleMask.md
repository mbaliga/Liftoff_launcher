# dockStripCapsuleMask (wave 69): the dock's capsule didn't mask scrolled icons, it just drew rounded behind them

Source: owner screenshot (red circles on the dock's left and right edges) with the note: "The rounded capsule shape
should behave like a mask. The edges that the icons disappear into are straight, not round following the shape of
the dock underneath."

## What was wrong

`DockRail.kt`'s `Strip` composable draws the dock's icon row (`Row`/`Column` with `horizontalScroll`/`verticalScroll`)
as a sibling of a separate background `Box` that carries the capsule shape (`RoundedCornerShape(50)`, via
`dockSurface`). Only the background was ever clipped to that shape - `Strip`'s own content had no clip of its own,
so `horizontalScroll`/`verticalScroll` fell back to clipping it to its plain rectangular layout bounds.

The static rest positions (scroll = 0 and scroll = maxValue) look fine regardless, because `Strip`'s own end padding
(`cornerClearance`, wave 62) already keeps the first and last icon clear of the curve. But every scroll position in
between puts whichever icon currently happens to sit at the physical viewport edge flush against it, with no
padding of its own - which is exactly where a square, unclipped icon shows its own straight corner instead of being
cut by the capsule's curve.

## Decision: clip `Strip`'s content to the same shape the background uses

```kotlin
val stripClip = if (style == DockStyle.Standard) Modifier.clip(shape) else Modifier
// ...
if (horizontal) Row(stripClip.then(Modifier.horizontalScroll(scrollState)).then(pad), ...)
else Column(stripClip.then(Modifier.verticalScroll(scrollState)).then(pad), ...)
```

Gated to `DockStyle.Standard` only: `Transparent` draws no surface at all (nothing to mask against), and `ThreeD`'s
shelf is its own bevelled trapezoid, not this capsule - clipping to the pill shape there would be wrong, not just
unnecessary.

## Verification

New test `DockStripMaskW69Test.W69_midScrollLeavesTheEdgeIconMaskedByTheCapsuleCurveNotASquareClip`: a 16-item
Standard dock in a fixed-size scene (so the dock's own top-left corner lands at the view's pixel `(0, 0)`), scrolled
to a mid position (not either protected rest extreme), then samples a real pixel at the physical left edge
(`x = 1, y = 50`, inside the capsule's quarter-circle cutout but outside its open interior) and asserts it is not
the icon tile's own color.

Confirmed failing (reads the icon tile's color at that pixel) with `stripClip` temporarily reverted to a no-op
`Modifier`, and passing again once restored. Full `:feature-dock:testDebugUnitTest` is green except the
pre-existing, already-documented `DockSheetW55Test` flake (unrelated - it fails on a `ContentDescription = 'Bravo'`
node lookup, nothing to do with this change).

## Not done

- No device verification that the fix looks right against a real finger-drag scroll, only a synthetic scroll via
  `performTouchInput`/`moveBy` in a Robolectric test.
- The exact pixel sampled (`x = 1, y = 50`) is tuned to this test's own fixed scene geometry (a 16-item dock at a
  known density/qualifier config), not a general-purpose "is this icon inside the capsule" check - it would need
  recomputing if the scene's dock height or density changes.
