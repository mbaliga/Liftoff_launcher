# desktopStaleFocus (wave 70): a hidden window's stale focus event could silently come back once it reappeared

Source: a backlog survey picked `feature-desktop` for its first-ever manual code review (never had one per the
decision-record history). A background agent did a careful read of `FreeformPlacement.kt`, `SurfaceFocus.kt`,
`SyntheticTouch.kt`, `PhoneInput.kt`, and the rest of the module, and found one real, reachable bug.

## What was wrong

`SurfaceFocus.setWindowFocus(token, true)` unconditionally set `windowFocused = token`, even for a token that
wasn't currently visible. The existing coverage only checked that this stale flag was masked immediately
afterward, by `focused()`'s `takeIf { it in visible }` guard, while the token stayed hidden - it never checked what
happens once that same token becomes visible again later with no fresh focus event.

At that point the old stale `windowFocused` value becomes valid again (the token is back in `visible`), silently
overriding the documented "shown last wins" rule and routing the phone's trackpad to the wrong display's surface.
This is reachable in practice: the same token persists across visibility toggles within one activity's lifetime,
and `onWindowFocusChanged`/`setVisible` are independent Android callbacks that can fire in either order, including
a stale focus-true event arriving just as a surface goes invisible.

## Decision: ignore a gain-focus event for a hidden token outright, don't just mask it later

```kotlin
fun setWindowFocus(token: Any, hasFocus: Boolean) {
    if (hasFocus) { if (token in visible) windowFocused = token } else if (windowFocused === token) windowFocused = null
}
```

## Verification

New test `DesktopWave2Test.EXT_03_aStaleFocusEventWhileHiddenDoesNotReviveOnceVisibleAgain`: shows `a`, then `b`;
hides `b`; sends a stale `setWindowFocus(b, true)` while hidden; shows `b` again (no fresh focus event); then shows
a third token `c` (so `c` is legitimately "shown last"). Asserts `c` is focused and `b` is not - isolating the
stale-focus effect from the correct "shown last" rule (an earlier draft of this test, without the third token,
couldn't tell the two apart).

Confirmed failing (asserting `c` focused, getting the stale `b`) with the fix reverted to the old unconditional
assignment, passing again once restored - done twice independently (once by the reviewing agent, once again from
the main session before merging). Full `:feature-desktop:testDebugUnitTest` is green (16 classes / 65 tests).

## Not done

- `FreeformPlacement.resolveOverlap`'s bounded candidate search (container corners + widget edges, not an
  exhaustive search) can return "no room" even when a valid spot exists elsewhere - confirmed via hand-worked
  examples it never returns an *overlapping* result (the existing fuzz test already guards that), so this is a
  placement-quality limitation per the function's own documented contract, not a correctness bug. Fixing it well
  would mean redesigning the candidate search.
- `DesktopSurface.kt`'s widget-drag gesture drops an intermediate drag frame's delta when `placeWidget` returns
  null (fully blocked) rather than carrying it forward - the same "stale frame" shape as other bugs in this
  codebase, but no deterministic repro could be built against a realistic packed layout (the candidate search is
  in practice good enough that it essentially never returns null except in genuinely-no-room scenarios). Left
  alone rather than force a speculative fix; extracting the per-frame accumulation into a testable pure helper
  would be the way to revisit this.
- `WidgetResizeHandle.kt`'s `pointerInput(sc)` keyed on scale (so a scale change mid-drag would reset the
  accumulated delta) and `DesktopSurfaces.isFocused` vs `DesktopInputBus.focused` computing "is focused" two
  slightly different ways were both read closely and judged unreachable given how every real call site in
  `DesktopActivity.kt` actually sequences register/visibility/focus/unregister.
- No device verification - found and fixed by reading the code against its own documented contract, not from a
  reported symptom.
