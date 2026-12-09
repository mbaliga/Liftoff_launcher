# dockScrollStuck (wave 65): a magnify drag left the dock permanently scrolled, Home unreachable

Source: the owner's screen recording - a press-and-drag on a 6-icon dock (comfortably fitting, clear margin either side at rest) left
the Home glyph scrolled out of view, a different app icon visible at the far right instead, and both now-visible end icons clipped by
the capsule's rounded corners (not a new instance of wave 62's bug - a *symptom* of the dock being scrolled to an arbitrary position the
wave 62 fix never had to account for). The dock stayed in this state even after the finger lifted and magnify fully disengaged.

## What was wrong

The dock's icon row is a `Row(Modifier.horizontalScroll(rememberScrollState())...)` - a real, independently-interactive drag-to-scroll
gesture, not just a measurement convenience. `trackMagnify` (wave 60's press-drag-release gesture) reads every touch event at
`PointerEventPass.Initial` without consuming anything, specifically so it never interferes with other gestures on the same rail - which
also means it can never stop `horizontalScroll`'s own gesture detector from reacting to the identical drag. Normally that is harmless:
a dock with spare room at rest has nothing to scroll (`maxValue == 0`), so there is nothing for a stray drag to do. But while a touch is
engaged, `DockRail` reserves the magnify spread's slack on both ends of the row (`slackDp`, tens of dp) - and for a dock with little to
no slack of its own, that reservation can make the row's own padded content momentarily wider than the viewport, making it briefly,
genuinely scrollable for the rest of that same touch. The user's own drag (already moving the magnify pointer) then also scrolls the
row, and nothing ever scrolled it back: Compose does not retroactively re-centre a scroll position once content shrinks back to fitting.

## Decision: restore the scroll position across the gesture, not disable the scroll gesture

Two approaches were tried; only the second shipped:

1. **Disable the scroll gesture via `horizontalScroll(..., enabled = !padded)`.** Tried first, and regressed a different, previously
   working case: `DockMagnifyDragRepro61Test` (wave 61's own regression guard, an 8-icon dock dragged continuously across a wide
   screen) started failing with icons overlapping mid-drag - toggling `enabled` on the scroll modifier right as `padded` flips briefly
   mis-measures the row. Dropped once the full suite caught it.
2. **Restore the pre-touch scroll position when the touch ends.** `DockRail` now hoists the `ScrollState` (instead of creating it fresh
   inside `Strip`) and keeps `preGestureScroll`, captured the moment `padded` becomes true; the moment it goes back to false, the scroll
   position is put back to exactly what it was, if anything moved it in between. The scroll gesture itself stays on throughout - nothing
   about ordinary scrolling (on a dock that genuinely overflows, with or without a touch) changes.

Verified: `DockGestureW60Test.DCK_04_gest_12` (a 6-icon dock with no spare room at rest, a continuous drag across the whole row, checks
the Home glyph is back exactly where it started once the touch ends) and `...gest_13` (a genuinely overflowing 10-icon dock, scrolled on
purpose before an unrelated magnify touch elsewhere - the owner's own scroll position must survive untouched, not get reset to 0).
Full `:feature-dock:testDebugUnitTest` green except the same pre-existing `DockSheetW55Test` flake documented in earlier waves.

## Not done

- Neither new test could be made to fail without its fix by forcing the exact original trigger (a genuine mid-drag scroll drift) - the
  Robolectric/Compose UI test harness did not reproduce `horizontalScroll`'s own gesture detector actually engaging under the synthetic
  touch sequences tried, the same limitation noted for magnify geometry earlier this session (semantics bounds not always reflecting a
  live gesture the way a real touch stream would). Both tests pass with the fix and would catch an *outright regression* (Home moving at
  all, or an owner's own scroll position changing), but neither is proof the exact reported mechanism is what they exercise. This is a
  defense-in-depth fix for the one plausible mechanism found by reading the code (the scroll-gesture conflict), not a confirmed
  root-cause fix verified against the owner's exact gesture.
- No device confirmation - the owner's own retest of the next build is the real test.
