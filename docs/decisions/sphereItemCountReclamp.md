# sphereItemCountReclamp (wave 74): a shrinking catalog could leave the coverflow surface stranded off-screen

Source: the same backlog-survey-driven review wave. `feature-sphere` had never had a manual review (or any unit
tests at all) before this pass.

## What was wrong

`SphereState.itemCount` was a plain `mutableStateOf` property with no side effect. `rememberSphereState`/
`rememberLauncherSurfaceState` write `state.itemCount = itemCount` on every recomposition - the normal, designed
path for when the launchable-app catalog changes (an uninstall, a filter). Nothing reclamped `position` when the
catalog shrank. If the user was scrolled near the old end of a large catalog and apps were then removed, `position`
stayed at its old, now out-of-range value. `maxIndex`/`maxPosition` shrink with the smaller `columnCount`, but
`transformFor`'s on-surface cutoff (`ao > SphereGeometry.range + 0.8`) then excludes every remaining column from
view, and `coverflowHitTest` returns -1 for every tap - the whole coverflow surface goes blank and untappable
until the user happens to drag far enough on their own to bring `position` back into range.

## Decision: reclamp `position` the moment `itemCount` changes, mirroring what `updateRows` already does

`itemCount` now has a custom setter (backed by a private `itemCountBacking`) that reclamps `position` to
`[minPosition, maxPosition]` immediately on every write, the same way `updateRows` already reclamps for row-split
changes.

## Verification

New `feature-sphere/src/test/kotlin/com/bos/sphere/feature/sphere/SphereStateTest.kt` (the module's first test
file; also added its first test dependency to `build.gradle.kts`): `shrinkingItemCountReclampsPositionSoTilesStayOnSurface`
builds a 10-item sphere, scrolls to position 9, shrinks to 3 items, and asserts position is back within
`maxPosition` AND the newly-focused tile is actually `visible` (not just numerically in range);
`growingItemCountDoesNotDisturbAnInRangePosition` guards against over-fixing. Confirmed the shrink test fails
(asserting the stale, out-of-range position) with the setter reverted to a plain property, and passes again with
the fix - done twice independently. Full `:feature-sphere:testDebugUnitTest` is green.

## Not done

- The duplicated smoothstep helpers (`SphereGeometry.smooth01` unclamped vs. `Globe.smoothstep`/
  `LauncherSurface.smoothstep01` clamped) and the publicly-settable `rows` property (which bypasses `updateRows`'s
  remap) were both read closely - neither is reachable given the module's actual call sites today (every real
  caller pre-clamps into the unclamped helper's range; both composables route through `updateRows` only), so
  fixing them would be speculative hardening rather than a demonstrated bug.
- No device verification that this exact scenario (uninstall while scrolled near the end) has been seen in the
  field - found and fixed by reading the state machine against its own contract, not from a reported symptom.
