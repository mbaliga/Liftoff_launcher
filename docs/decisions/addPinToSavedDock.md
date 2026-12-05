# addPinToSavedDock (wave 80): pinning to another workspace was shadowed by that workspace's own stale saved dock

Source: `docs/decisions/dockCaptureDueCrossSurface.md`'s (wave 79) own "Not done" section flagged this exact, separate
question as noticed but out of scope there: `WorkspaceHooks.onSwitched`'s dock swap
(`HomeDockKeys.forWorkspace(dockOf(homeArrangement), dockPins)`) prefers a workspace's *saved arrangement's* `dock`
over its live `dockPins` field whenever the arrangement already has one, so a workspace's own dock edits could, on
some later switch, be shadowed by its own stale saved snapshot. Re-read `onSwitched`, `forWorkspace`, `dockOf`,
`HomeDockKeys`, and every write path that touches `dockPins` or `homeArrangement` in `Workspaces.kt`,
`WorkspaceJson.kt` and `DockLayer.kt` from scratch against that note rather than trusting its framing; one concrete,
reachable write path turned out to hit exactly the shadowing the note described.

## What was wrong

`HomeDockKeys.forWorkspace` (`feature-dock/.../DockModel.kt:162-163`) is unconditional about which source wins:

```kotlin
fun forWorkspace(arrangementDock: List<String>?, legacyPins: List<DockItemRef>): List<String> =
    arrangementDock ?: encodeAll(legacyPins)
```

Whenever a workspace's saved `homeArrangement` already has a `"dock"` key - which every workspace that has ever been
left once while hooks were ready does, since `switchTo`'s leaving branch and `applyActive`'s deferred-capture branch
both always bake one in - `onSwitched` (`app/.../DockLayer.kt:65-70`) uses that saved array verbatim and never looks
at the workspace's own `dockPins` field at all. That is fine as long as every write path that changes a workspace's
`dockPins` directly also updates that workspace's `homeArrangement.dock` to match, the way `linkGroup` already does
for a non-active workspace (`Workspaces.kt`, using `ProfileArrangements.withPin`). `addPinTo` did not:

```kotlin
// addPinTo, before this fix
fun addPinTo(id: String, ref: DockItemRef) = update { s -> s.copy(workspaces = s.workspaces.map {
    if (it.id == id) it.copy(dockPins = DockPins.add(it.dockPins, ref)) else it
}) }
```

`addPinTo` (PAL-08, `Workspaces.kt:157`) is reachable from Radar's own, ordinary "Add to workspace" chooser
(`AppActionList.pickerChoices`, `AppActionList.kt:90-106`, `MenuAction.AddToWorkspace`) and is explicitly documented
to work on "not necessarily the active" workspace - the picker lists every workspace, not only the inactive ones.

Concrete, non-adversarial sequence:
1. The user creates workspace "Work" and visits it at least once, then switches away. Leaving it (`switchTo`'s
   `h.captureHome()` branch, `Workspaces.kt:219-230`) bakes the live dock state into `Work.homeArrangement`'s own
   `"dock"` key - say it is empty, `{"pages":"P","dock":[]}`.
2. Later, with "Work" inactive, the user long-presses an app in the drawer or Radar and picks "Add to workspace" ->
   "Work" (an entirely ordinary action, PAL-08). This calls `addPinTo("Work", ref)`: `Work.dockPins` becomes `[ref]`,
   correctly - but `Work.homeArrangement` is untouched, so its saved `"dock"` is still the stale `[]`.
3. The user switches to "Work". `switchTo` applies `Work.homeArrangement` (dock `[]`) and calls `h.onSwitched(target)`
   with `target.dockPins == [ref]`. `AppWorkspaceHooks.onSwitched` computes
   `HomeDockKeys.forWorkspace(HomeDockKeys.dockOf(Work.homeArrangement), Work.dockPins)` = `forWorkspace([], [ref])` =
   `[]` (the saved, non-null array wins outright) and writes that empty list into the live, shared dock store
   (`HomeExtrasStore`). The just-added pin is gone from the rail the moment "Work" is entered.
4. Worse, `DockPinBinding`'s own store-change collector (`DockLayer.kt:300-305`) then mirrors that now-empty shared
   store back onto the active workspace (`manager.mirrorPins`, since "Work" is now active) - so the pin is erased
   from the persisted model too, not just the live display. The user has no indication anything reverted; the pin
   they just added is simply gone the moment they open that workspace.

This is a real, observable bug, not merely a theoretical ordering concern: it needs no detached hooks, no second
live surface and no timing - only the ordinary "Add to workspace" action followed by an ordinary switch, and it
silently discards the user's own edit. It matches SPEC_STATUS.md's WSP-07 requirement ("a copy takes the
arrangement, dock...") and PAL-08's own description (`AddToWorkspace` picks a workspace "to add the app to") -
nothing in either requirement says the add can be lost on the next switch.

## Decision: `addPinTo` keeps a workspace's saved arrangement in lockstep with its `dockPins`, the way `linkGroup` already does

`linkGroup`'s non-active-workspace branch (`Workspaces.kt`) already solves this exact problem for its own pin write,
using `ProfileArrangements.withPin` (`ProfileSwitching.kt:97-106`) to fold the new pin into the saved arrangement's
`"dock"` array (a no-op when the arrangement has no `"dock"` key yet, or already contains the pin). `addPinTo` now
does the same:

```kotlin
// Workspaces.kt
fun addPinTo(id: String, ref: DockItemRef) = update { s -> s.copy(workspaces = s.workspaces.map {
    if (it.id == id) it.copy(dockPins = DockPins.add(it.dockPins, ref), homeArrangement = ProfileArrangements.withPin(it.homeArrangement, ref)) else it
}) }
```

This is the narrower and more consistent of the two options the open question raised (keep every write path in
lockstep, vs. make `onSwitched`/`forWorkspace` prefer the live field unconditionally): it reuses the exact helper and
pattern the module already established for this, adds no new dependency, and does not touch `forWorkspace`'s own
precedence rule (a workspace saved before the dock moved into the arrangement still correctly falls back to its
legacy `dockPins` when the arrangement has no `"dock"` key at all - `forWorkspace(null, legacyPins)`). Changing
`forWorkspace` itself to always prefer `dockPins` was considered and rejected: `dockPins` is only ever current for
the *active* workspace (mirrored on every edit) or a workspace just written to directly; for any other workspace the
saved arrangement's own `"dock"` is the only value that was ever meant to represent what a second live dock surface
(the desktop) wrote while this workspace was active, and wave 79's fix already depends on that precedence being
right in the normal case.

## Verification

Extended test `WorkspaceTest.kt`: new
`PAL_08_addPinToAnInactiveWorkspaceUpdatesItsOwnSavedDockToo`. It switches to a workspace, gives it a saved
arrangement whose `"dock"` is `[]` (simulating one captured during an earlier visit), switches away so that
arrangement is baked into the workspace while it is inactive, then calls `addPinTo` on that same, now-inactive
workspace and asserts the pin lands in both `dockPins` and the decoded `"dock"` of its own saved `homeArrangement`.

Revert-and-confirm, run from this session (`--offline` throughout, after adding `sdk.dir=/opt/android-sdk` to
`local.properties`, which this worktree checkout did not carry):
1. With the fix in place: `./gradlew --offline :feature-dock:testDebugUnitTest --tests "com.bos.sphere.feature.dock.WorkspaceTest"`
   -> **BUILD SUCCESSFUL**, 21 tests, 0 failures.
2. Reverted the fix only, keeping the new test (`git stash push -u` on just
   `feature-dock/src/main/kotlin/com/bos/sphere/feature/dock/Workspaces.kt`): same command -> **FAILED**,
   `PAL_08_addPinToAnInactiveWorkspaceUpdatesItsOwnSavedDockToo` fails with `java.lang.AssertionError` at the
   "the pin must also land in the saved arrangement" assertion; 21 tests completed, 1 failed.
3. Restored the fix (`git stash apply` the same stash, then dropped it): re-ran with `--rerun-tasks` ->
   **BUILD SUCCESSFUL**, 21 tests, 0 failures, all 194 tasks freshly executed (not from cache).

Also ran the full `:feature-dock:testDebugUnitTest` suite (378 tests, one more than wave 79's 377 for the new test)
with the fix in place: green except the same pre-existing, unrelated failure wave 79's own record already named,
`DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu` (a dock icon's long-press menu
assertion, nothing to do with workspaces, pins or saved arrangements).

## Not done

- Did not touch `HomeDockKeys.forWorkspace` or `dockOf` themselves; the precedence they implement (a saved
  arrangement's own `"dock"` wins when it has one) is correct and depended on elsewhere (wave 79's fix); the gap was
  only that one write path did not keep the two fields in lockstep the way the rest of the module already does.
- Did not audit every other direct `dockPins` writer for the same gap beyond confirming the two already in scope:
  `linkGroup`'s non-active branch already does this correctly (the existing pattern this fix copies); `deleteGroup`
  removes a deleted group's pin from every workspace's `dockPins` without touching any workspace's saved
  `homeArrangement`, which could leave the same kind of stale entry behind (an *extra* pin surviving in a saved
  snapshot, the mirror image of this bug) - but `SPEC_STATUS.md`'s WSP-05 row already names a related, accepted gap
  ("stale pins of a deleted group remain invisible in other workspaces' saved docks"), and fixing that is a separate
  question left alone here to keep this fix narrow.
- No device verification: this was found and fixed by reading `addPinTo`/`linkGroup`/`onSwitched`/`forWorkspace`
  against each other and the wave 79 record's own open question, not from a reported field symptom, and it has not
  been reproduced on a real phone with the real Radar "Add to workspace" chooser.
