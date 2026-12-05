# dockCapsuleClip (wave 62): the capsule dock clipping the first/last icon slots

Source: the owner's annotated screenshot (two red circles) showing a thin sliver clipped off the leftmost and rightmost dock icons.

## What was wrong

`RoundedCornerShape(50)` (wave 60's capsule dock, `docs/decisions/dockMagnify.md`/`DockCapsuleW60Test`) radii always `min(width,
height) / 2`. At the Standard style's resting height (a 52dp slot plus a 10dp margin on each side = 72dp), that is a 36dp corner radius
— far bigger than the fixed 22dp/12dp radius the row's own edge padding (`base = 10f`) was tuned around before the capsule shape shipped.
A 52dp-wide icon slot sitting only 10dp from the dock's own end has its own square corner land just past the capsule's rounded
boundary (the corner's own circle equation: a point 10dp down from the flat edge needs to stay within `sqrt(36² - 26²) ≈ 24.9dp` of the
circle's centre to clear it, i.e. needs at least `36 - 24.9 ≈ 11.1dp` of margin, not 10) — clipping a thin diagonal sliver off the icon,
exactly matching the screenshot.

## Decision: compute the extra margin the capsule's own corner needs, add it only where it applies

`DockMagnify.capsuleEdgeClearance(crossSize, nearOffset)` solves the corner circle's own geometry for the extra margin a square slot's
bounding box needs to stay clear of the capsule boundary, given the dock's own short-axis size and how far the slot already sits from
the flat edge. `DockRail.kt` computes this once, at the dock's resting (unmagnified) cross-axis size, and adds it only to the row's
main-axis edge padding for the **Standard** style — Transparent draws no surface at all (nothing to clip to), and ThreeD draws its own
bevelled trapezoid shelf, not this rounded rect, so neither needs the correction. The engaged-touch slack reservation
(`DockMagnify.slackDp`, tens of dp) already dwarfs this correction, so it does not need to be recomputed dynamically while magnify is
active.

Verified: `DockCapsuleClipW62Test.kt` (new) pins the clearance formula's exact geometry, proves the *old* 10dp margin really did clip
the resting slot's corner against the real `RoundedCornerShape(50)` (not just the formula's own arithmetic repeated), and proves the
fixed margin keeps the resting slot's whole bounding box inside the capsule at both ends. Full `:feature-dock:testDebugUnitTest` green
except the same pre-existing `DockSheetW55Test` flake documented in earlier waves (confirmed passing standalone).

## Not done

- No device confirmation — verified against the real `RoundedCornerShape` geometry in a JVM test, not seen on a phone.
- The clearance is computed once at the Standard style's resting height; if a future change makes the dock's resting height itself
  configurable (not currently the case), this would need to read that actual value rather than the hardcoded `SLOT_DP + 2 * base`.
