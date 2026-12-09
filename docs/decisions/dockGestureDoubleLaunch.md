# dockGestureDoubleLaunch (wave 63): a reorder drag or workspace swipe also launched an app

Source: a `/code-review` pass (high effort) over `DockMagnify.kt`/`DockRail.kt`, run proactively this wave since that code shipped two
waves of bug fixes in a row (dockMagnifyBunch, dockCapsuleClip) and deserved a second, independent look before being called settled.

## What the review found

The press-drag-release launch gesture (wave 60, `trackMagnify`) is one `pointerInput` attached to the whole rail, reading every pointer
event at `PointerEventPass.Initial` without consuming anything — deliberately, so taps, long presses, the per-item reorder drag and the
Home chip's own workspace-switch drag all still work exactly as before. The cost of that design: `trackMagnify` sees the *entire* raw
gesture for any press on the dock, independently of whatever a child gesture detector does with the same events. Three real
consequences, all confirmed by reading the code and reproduced by a test that fails without the fix:

1. **Reordering an icon also launched one.** `DockSlot`'s `reorderDrag` (`detectDragGesturesAfterLongPress`) opens the item menu on long
   press, then closes it (`onDragBegin()`, which only reset `menuFor`) once the drag actually moves. `trackMagnify` has no idea a reorder
   is in progress; on release it saw `menuFor < 0` (already closed) and `cancelled == false` (the drag stayed on the dock) and launched
   whatever icon ended up under the finger — in addition to the reorder itself already firing via `onDragEnd`.
2. **Swiping the Home chip to switch workspace also launched a neighbour.** Same shape: the chip's own
   `detectHorizontalDragGestures` (switch workspace past 40px) runs independently of `trackMagnify`, which saw the same drag and launched
   whichever icon the swipe happened to end over.
3. **A mouse/stylus click with magnify off still ran the gesture's launch path.** The 3D dock style creates a `MagnifyField` for its
   tooltip even when the separate "Magnify icons" setting is off, so `field.gestureActive` is `false`. The *touch* Release branch of
   `trackMagnify` already correctly skips `onGestureRelease` when `gestureActive` is false; the *mouse/stylus* Release branch did not —
   it called `field.onGestureRelease(cancelled && field.gestureActive, c.position)`, which collapses to `onGestureRelease(false, ...)`
   whenever `gestureActive` is false, i.e. always "not cancelled" — so every mouse click on a ThreeD, magnify-off dock launched twice:
   once from the per-item `clickable`, once from this path.

A fourth, lower-severity finding: `onGestureRelease`'s hit-test maps a magnified member back to an item index via `r.ids[i] - 1`, relying
on the sentinel ids (`CHIP_ID = 0`, `DIVIDER_ID = 500`, `ENABLE_ID = 1000`) staying numerically far outside `items.indices` rather than
excluding them explicitly. Not an active bug today (a dock would need 500+ items), but a trap for a future change to those constants.

## Decision: suppress the launch path when another gesture has claimed the touch; gate the mouse branch like the touch branch; exclude sentinels explicitly

- `DockRail.kt`: a new rail-level `externalDragClaimed` flag, set the moment a reorder drag (`onDragBegin`) or the Home chip's own drag
  (`onDragStart`) begins, read and cleared by `field.onGestureRelease` for that same release — the flag only needs to span one
  continuous gesture, and the next press always starts it fresh, so there is no separate "drag ended" signal to plumb.
- `DockMagnify.kt`: the mouse/stylus Release branch now gates `field.onGestureRelease` behind `field.gestureActive`, exactly like the
  touch Release branch already did.
- `DockRail.kt`: `onGestureRelease`'s hit mapping now excludes `CHIP_ID`/`DIVIDER_ID`/`ENABLE_ID` explicitly (`SENTINEL_IDS`) rather than
  relying on their numeric gap from `items.indices`.

Verified: three new tests in `DockGestureW60Test.kt` (`DCK_04_gest_09/10/11`) — each confirmed to actually fail without its matching fix
(temporarily reverted one line at a time, reran, restored) before being left in place as a permanent regression guard. Full
`:feature-dock:testDebugUnitTest` green except the same pre-existing, order-dependent `DockSheetW55Test` flake already documented in
earlier waves (confirmed passing standalone).

## Not done

- No device confirmation — everything here is Robolectric/Compose UI test-verified, not confirmed by a real reorder drag or workspace
  swipe on a phone.
- The sentinel-id fix (finding 4) is defensive, not a response to an observed failure; no test reproduces it as a live bug today.
