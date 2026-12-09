# edgeBulgeCleanup (wave 66b): a `/code-review` pass turned up cleanup from the wave 60 notch rewrite

Source: the wave 67 backlog survey picked `feature-grid` for a `/code-review` pass (it had never had one). The review itself
resolved against the most recent commit touching that path - wave 60's notch/bulge spline rewrite - rather than a fresh look at the
module's bulk (grid layout, folders, drag-drop), which is a separate, still-open item for a future wave. What it found was four real,
if modest, issues left behind by that rewrite:

## What was wrong

1. **A stale KDoc and a stale comment pointed at deleted code.** `GlanceNotch.SHOULDER_DP`'s doc said it was "kept only for the
   geometry tests that exercise `NotchShape.shoulderAt`" - but that same wave-60 commit deleted `shoulderAt`/`shoulderPoints` and the
   tests that exercised them. `SHOULDER_DP` itself had become fully dead (no reader anywhere but that doc comment). `GlanceHome.kt:471`
   also still described an `hs` parameter and a `GlanceNotch.SHOULDER_DP` default that `NotchShape.path` no longer has at all.
2. **A test's name promised more than its assertions checked.** `theBodyBetweenTheTwoCurvesIsExactlyAsWideAsFlareAndCornerLeave`
   claimed to verify the flat run spans `(f + c)` to `(w - f - c)`, but its two assertions only checked the pre-existing "over" bleed
   past the outer edges - a regression in the `reach = f + c` formula itself would pass this test untouched.
3. **`flareSpline`'s per-point helper boxed a `Pair<Float, Float>` for every control/end point** - 48 short-lived allocations per
   `path()`/`edgePath()` call - where the pre-wave-60 implementation was allocation-free. This runs every frame of the notch's
   pop-in/out spring animation (`GlanceHome.kt`'s `drawBehind`), so it is avoidable GC churn on a real per-frame hot path, not a one-off.
4. **A leftover self-correcting comment** in `edgePath` ("Top half: reach grows upward from the bottom... no - this traces the END of
   the length...") read as the author's own discarded first draft, left in the shipped code.

## Decision: fix all four, in the existing style

1. Deleted `SHOULDER_DP` and its stale KDoc entirely (`GlanceNotch.kt`); rewrote the `GlanceHome.kt:471` comment to describe what
   `NotchShape.path` actually does now (one continuous spline, no shoulder parameter or concept).
2. Added `W66_theFlatRunItselfSpansExactlyFromReachToWMinusReach` (`EdgeBulgeShapeW60Test.kt`), which samples the *actual drawn curve*
   via `android.graphics.PathMeasure` (not just its bounding box) to pin the flat run's real x-span. This needed the test class
   annotated `@GraphicsMode(NATIVE)` (it wasn't before - `getBounds()` alone worked under Robolectric's legacy shadow, but
   `PathMeasure` does not), matching the annotation `EdgeBulgeShapeShotW60Test` already uses for the same reason.
3. Rewrote `flareSpline`'s `point()` helper as two float-returning functions (`px`/`py`) instead of a `Pair`-returning one, so no
   allocation happens per control/end point - `EdgeBulgeShape.kt:58-73`. Behaviour is identical; this is a pure allocation removal.
4. Rewrote the leftover comment in `edgePath` to state the (already-correct) transpose relationship directly, with no visible
   first-draft reasoning left in.

Verified: the new test fails (minX/maxX never found at `y = h`, confirming it needed `NATIVE` graphics) without the `GraphicsMode`
annotation, and separately catches a deliberately broken `reach` formula (`minOf(f, w/2f)` instead of `minOf(f + c, w/2f)`) that the
old assertions would have let through silently - confirmed by temporarily breaking the formula, seeing this test (and only this one)
fail, then restoring it. Full `:feature-grid:testDebugUnitTest` and `:core-design:testDebugUnitTest` are green.

## Not done

- The deleted monotonicity/no-vertical-tangent tests (removed because they exercised the retired `shoulderAt` helper directly) were
  not replaced with an equivalent test against the real spline - `EdgeBulgeShapeShotW60Test`'s existing screenshot tests are the
  project's current mitigation for that property (a human judging the rendered curve), not a unit assertion. Reconstructing it would
  mean sampling `PathMeasure` tangents segment-by-segment near the curve's two ends; left out of this pass as disproportionate effort
  for a low-severity finding on already-shipped, visually-verified code.
- `feature-grid`'s actual bulk - grid layout, folders, drag-drop, page management, the ~33k lines the wave 67 survey flagged as never
  having had a `/code-review` pass - was NOT reviewed by this pass; it resolved to the single most recent commit on that path (wave
  60's notch rewrite) rather than the module's substance. That remains open for a future wave.
