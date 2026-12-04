# puckHubFloorThreshold (wave 72): the ring/label overlap floor only protected windows >= 300dp

Source: a backlog-survey-driven review wave covering the remaining un-reviewed modules. A background agent did a
careful manual read of `core-input`, cross-checking `PuckLayout.hubRadius()` against the actual ring geometry it
feeds (`PuckSectionsGeometry.ring()` in `feature-grid`) and the documented purpose in `docs/decisions/drawerRing.md`.

## What was wrong

`PuckLayout.hubRadius(minSideDp)` computed `min(minSideDp * 0.34f, 190f)`, floored to `MIN_HUB` (120dp) **only when
`minSideDp >= 300f`**. That floor's documented purpose is to keep the shortcut ring clear of the drawer's group
labels on small windows. Working out the actual geometry shows the ring overlaps the labels whenever the raw hub
comes out below ~108dp - which happens for any `minSideDp` under roughly 318dp, not just under 300dp. Because the
gate used an arbitrary round number instead of the real threshold, every window in [0, 300)dp got no protection at
all - the opposite of what's needed, since smaller windows need the floor more, not less. On a legitimately common
configuration (a narrow split-screen/multi-window launcher, 259-299dp wide) the shortcut ring would visually
overlap the group labels it's drawn against. Existing tests (`PuckSectionsGeometryTest`) only exercised
`minSideDp` values of 300 and above, so this gap was never caught.

## Decision: drop the gate, the floor always applies

```kotlin
fun hubRadius(minSideDp: Float): Float = min(minSideDp * 0.34f, 190f).coerceAtLeast(MIN_HUB)
```

## Verification

New test `InputStreamTest.INP_19_the_min_hub_floor_also_protects_windows_just_under_300dp`:
`hubRadius(290f) == MIN_HUB` and `hubRadius(299.9f) == MIN_HUB` (both below the floor without the fix: 290*0.34 =
98.6, 299.9*0.34 ≈ 101.97). Confirmed failing (getting 98.6) with the `>= 300f` gate restored, passing again once
removed - done twice independently (once by the reviewing agent, once again from a separate verifying agent).
Full `:core-input:testDebugUnitTest` is green.

## Not done

- No device verification that a real narrow split-screen window shows the overlap - found and fixed by working
  out the geometry against the module's own documented contract, not from a reported symptom.
