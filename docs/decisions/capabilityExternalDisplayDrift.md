# capabilityExternalDisplayDrift (wave 73): two definitions of "external display", one of them missed the memo

Source: the same backlog-survey-driven review wave. A background agent read all of `core-capabilities` and
cross-checked every call site of `CapabilityEvaluator` across the app.

## What was wrong

1. **`externalDisplays()` vs `tier()`'s own "external" check.** `tier()` only counts a display as external when
   `!it.isDefault && it.canHostTasks == true` - correctly excluding mirrors and Presentation/private displays
   (already proven by `MirroredTierTest`). But the public `externalDisplays()` function, which drives the
   "launch_display" and "external_desktop" capability rows, was just `i.displays.filter { !it.isDefault }` - no
   `canHostTasks` filter at all. `SearchOverlay.kt` had already worked around this by manually re-filtering with
   `.count { it.canHostTasks == true }` after calling it - direct evidence the function's own contract had
   drifted from `tier()`'s. Reachable consequence: a device with a mirrored second display (same pixel size,
   `canHostTasks = false`) would show "Launch on a chosen display: On" with nothing real to launch into, and on a
   desktop-windowing-capable device (T3) with only a mirrored display, "external_desktop" could falsely read On.

2. **`private_space`'s stale reason/fix.** Its `reason`/`fix` branched only on `apiLevel`, never clearing once the
   capability was actually On (`apiLevel >= 35 && isHomeRole`). Every other grant-style row in `evaluate()` (home_role,
   pin_shortcuts, `grant()`, keyboard/pointer/controller, launch_display, external_desktop) already nulls its
   reason/fix once satisfied - `private_space` was the one exception, producing a contradictory row like "Private
   space: On - Needs the home role (Set Liftoff as the home app)" on a device where it's already working.

## Decision: match `externalDisplays()` to `tier()`'s own rule; null `private_space`'s reason/fix on the same condition both use

```kotlin
fun externalDisplays(i: CapabilityInputs): List<DisplayInfo> = i.displays.filter { !it.isDefault && it.canHostTasks == true }
```

`private_space`'s `reason`/`fix` now check `apiLevel >= 35 && isHomeRole` first and return null in that case,
falling back to the original messages otherwise.

## Verification

Three new tests in `CapabilityEvaluatorTest.kt`: a mirrored-only display doesn't count as an external surface; a
mirrored display can't turn on `external_desktop` even with desktop windowing and T3; `private_space` has no
leftover reason/fix once it's On. Confirmed each fix failing in isolation with the other restored (the mirrored-
display tests fail without fix 1, the leftover-reason test fails without fix 2) and passing with both in place -
done twice independently. Full `:core-capabilities:testDebugUnitTest` is green.

## Not done

- `CapabilityRegistry.kt` (the Android-framework-facing `snapshot()` reader) has no unit-test coverage in this
  module (no Robolectric/Mockito dependency) - read carefully and found consistent with the pure-logic
  expectations, but not independently testable at this layer.
- No device verification of the mirrored-display scenario - found and fixed by reading the two definitions side
  by side, not from a reported symptom.
