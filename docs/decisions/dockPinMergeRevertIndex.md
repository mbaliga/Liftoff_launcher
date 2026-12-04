# dockPinMergeRevertIndex (wave 71): undoing an unpin could put the ref back in the wrong spot

Source: a backlog survey picked `core-catalog`'s layout-edit/undo engine (HOM-12) for a manual review pass focused
on what wave 13's existing decision record (`core-catalog's` README entry) didn't already cover. A background
agent read `LayoutEditSession.kt`, `UndoStack.kt`, `LayoutDockEditSession.kt`, `HomeEdit.kt`, `DropRule.kt`,
`ColumnFill.kt`, `EditWorkspaceSwitch.kt`, and `EditGraveyard.kt`, and found one real, reachable bug.

## What was wrong

`DockPinMerge.revert(current, before, after)` reinserts a ref that an edit removed (present in `before`, absent
from `after`) by splicing it into the `result` list it's rebuilding from `current`. The old code computed the
insertion point as `before.indexOf(r)` - the ref's *raw index in the original `before` list* - and applied that
index directly to `result`.

That's only correct if `current`'s composition still lines up 1:1 with `before`'s. Once the rail had picked up an
item `before` never had (exactly the "the rail was edited since" scenario this class's own docstring calls out),
the raw index no longer points at the right neighbours. Concretely: `before=[A,B,C]`, `after=[A,C]` (B unpinned),
and the rail later had `X` pinned at the front so `current=[X,A,C]`. Undoing should put B back next to its real
neighbours A and C, giving `[X,A,B,C]`. The old code spliced B in at raw index 1 of `result`, giving `[X,B,A,C]` -
B landing in front of A, wrong.

## Decision: track a running cursor into the actual result list, not stale `before` indices

Rewrote `revert` to walk `before` in order while tracking where it currently is in `result` (advancing past each
already-present ref's real position there), splicing a removed ref back in at that running cursor instead of its
raw `before` index. The function's documented contract and existing cases (added-refs removal, pure-reorder
short-circuit) are unchanged - only the reinsertion position for the drifted case is different.

## Verification

New test `LayoutDockUndoTest.HOM_12_unpinPutBackNextToItsRealNeighboursNotItsRawOldIndex`:
`DockPinMerge.revert(["x","a","c"], ["a","b","c"], ["a","c"])` must return `["x","a","b","c"]`.

Confirmed failing (returning `["x","b","a","c"]`) with the old raw-index logic restored, and passing again with
the fix - done twice independently (once by the reviewing agent via `git stash`, once again from the main session
by swapping the file for the pre-fix version). The existing three `DockPinMerge.revert` assertions were checked by
hand against the new algorithm and still produce their original expected results. Full `:core-catalog:testDebugUnitTest`
is green.

## Not done

- `LayoutDockEditSession.observe`/`observePins`'s "same gesture" coalescing (merging a second pin step into an
  already-changed entry within the documented 400 ms window) was read closely - it's theoretically possible for
  an unrelated action landing in that window to merge into the wrong entry, but no case was found where this
  produces a wrong *result* rather than just one undo entry covering two gestures, and the class's own
  documentation leaves room for this being intentional debounce behavior. Flagged, not fixed, to avoid guessing at
  intended behavior.
- `LayoutEditSession.kt`/`UndoStack.kt`, `HomeEdit.kt`, `DropRule.kt`'s dwell hysteresis, and `ColumnFill.kt`'s
  bin-packing were all read closely by hand-worked examples and held up - no second bug found in this pass.
- No device verification - found and fixed by reading the code against its own geometry/ordering contract, not
  from a reported symptom.
