# gridDragGeometryDrift (wave 67): the grid drag preview and its commit could disagree by one card

Source: the wave 67 backlog survey picked `feature-grid` for a deep `/code-review` pass (the module had never had one - a prior
automated pass this same wave had accidentally scoped itself to a single old commit instead). A background agent did a careful manual
read of `GridHome.kt`'s drag/reorder state machine, `WheelDrawer.kt`, and the folder-edit logic, and found one real, narrow issue: the
live drag-reflow preview and the actual drop commit computed their coverflow geometry two different, independently-duplicated ways.

## What was wrong

`GridHome.kt` has two places that compute where a dragged item would land on a coverflow page: `dropTarget()` (drives the live reflow
preview shown during the drag - the "ghost") and `dropTargetNow()` (inside the gesture's long-lived `pointerInput`, used to actually
commit the drop). Both needed the page's coverflow scrub position clamped to a valid range via `clampedCover`, and both needed to
compute that range against the page *with the dragged item already removed* (`rest`) - but `dropTarget()` passed `clampedCover` the
already-filtered page, while `dropTargetNow()` passed it the **unfiltered** `base` page, even though it sized the rest of the geometry
(`PageGeometry.of`'s own `count` parameter) at the filtered `rest.size`.

Concretely: for a coverflow page with 4 items, dragging the 4th, `rest` has 3 items (valid focus range `0..2`). If the raw scrub value
was at `3` (the *unfiltered* page's own last index), `dropTarget()`'s preview clamped it to `2`, but `dropTargetNow()`'s commit left it
at `3` unclamped - geometry built for a 3-item page whose focus thinks it's one past its own last item. `CoverflowGeometry.center()`
shifts every card's drawn x-position based on how far it is from the focus position, so this one-slot mismatch in focus shifted where
the commit's own hit-test (`geom.nearest(x)`) placed the touch point, relative to where the preview had just shown the card sitting.
Dragging a coverflow page's last card to its own visible position could therefore commit one card off from the ghost's own position.

## Decision: one shared function, not two independently-maintained copies of the same formula

Extracted `restPageGeometry(base, rest, page, coverPos, areaSize, prefs, landscape): PageGeometry` (`GridHome.kt`, next to
`clampedCover`) as the single place that builds "the geometry a reorder drag computes its drop index against." Both `dropTarget()` and
`dropTargetNow()` now call it instead of duplicating the formula - not just fixing today's specific clamp mismatch, but removing the
two call sites' ability to drift apart again in a future edit, which is how this bug happened in the first place (both were correct
when first written; one was later touched without the other).

## Verification

The reviewing pass's first instinct was a Compose UI drag-gesture test reproducing the exact symptom, but it found Coverflow's own
"front-most card wins" hit-testing makes neighbouring cards' touch targets overlap at this extreme scrub position, making a reliable
synthetic repro of the full gesture flaky. Testing the now-shared `restPageGeometry` function directly instead avoids that: a new test,
`HomeItemsWiringTest.kt`'s `W67_restPageGeometryClampsTheCoverflowFocusAgainstTheFilteredPageNotTheUnfilteredOne`, builds a 4-item
coverflow page, scrubs to the unfiltered page's own last index (3), and asserts the resulting geometry's focus is `2` (the filtered
page's last index), not `3`. Confirmed failing (asserting `2`, getting `3`) when `restPageGeometry`'s clamp is temporarily reverted to
clamp against `base` instead of the filtered page, and passing again once restored. Full `:feature-grid:testDebugUnitTest` is green.

## Not done

- No synthetic reproduction of the exact end-to-end gesture (the full drag-and-release through Compose's touch-input testing) - the
  reviewing pass's own attempt confirmed this specific scrub-position scenario hit-tests unreliably in that harness, for reasons
  unrelated to this bug (Coverflow's own overlapping touch targets at the extreme end of a page). The unit test above exercises the
  actual root-cause function instead.
- `WheelDrawer.kt` and the folder-edit logic (`HomeEdit.kt`, `DropRule.kt`) were read closely in the same pass and found sound - no
  further action there, but they were reviewed in one pass each, not exhaustively.
- No device verification that this exact one-slot drift was ever user-visible (found by reading the code against its own geometry
  contracts, not from a reported symptom) - it is a real, reachable code path, not a confirmed field incident.
