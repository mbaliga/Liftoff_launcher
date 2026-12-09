# dockCaptureDueCrossSurface (wave 79): a deferred capture baked another workspace's live dock pins into the one that was left

Source: an adversarial review panel flagged `WorkspaceManager`'s `captureDue` mechanism (`feature-dock/.../Workspaces.kt`)
as unsafe now that the dock module has two independent live surfaces (the phone's home and the desktop surface's own
dock, `DesktopDockProvider`). Re-read `Workspaces.kt`, `DockLayer.kt` (`AppWorkspaceHooks`, `DockPinBinding`) and
`DesktopDockProvider.kt` from scratch against the panel's claim rather than trusting its description; the bug is real
and reachable.

## What was wrong

`switchTo(id)` (`Workspaces.kt`, the `!h.ready` branch) runs whenever the active workspace changes while
`WorkspaceRepository.hooks.ready` is false (the phone's home is not composed, e.g. screen off or another app on
screen). It flips `activeId` and sets `captureDue` to the workspace being left, but does nothing with the shared dock
pin store - it defers that to `applyActive()`, later, when the hooks reattach:

```kotlin
// applyActive(), before this fix
if (due != null && hooks().ready) {
    val live = hooks().captureHome()   // bakes extras.state.value.dock, whatever it holds *now*
    ...
    workspaces = s.workspaces.map { if (it.id == due) it.copy(homeArrangement = live ?: it.homeArrangement, ...) else it }
```

`AppWorkspaceHooks.captureHome()` (`DockLayer.kt:58-63`) always bakes the one process-wide pin store
(`HomeExtrasStore`, `extras.state.value.dock`) into whatever arrangement it captures. Deferring this was safe when
only the phone's home could ever touch that store - with the phone's UI torn down, nothing could write to it, so
"whatever it holds when hooks reattach" was still exactly what the leaving workspace had. That assumption breaks for
the desktop surface: `DesktopDockProvider.Content` calls `DockPinBinding.ensure(context)` unconditionally (`DockLayer.kt:50`),
and `DockPinBinding`'s `pinSink` (`DockLayer.kt:295-299`, reached from `DockHub` -> `WorkspaceManager.setPins`) writes
the shared store and mirrors the edit onto whichever workspace is "active" **with no check on `hooks.ready` at all**.

Concrete sequence: workspace A active, phone home not composed (`hooks.ready == false`). User switches A -> B from the
desktop dock (`ProfileChipRow` -> `spec.manager.switchTo(b)`, reachable from `DesktopDockProvider`'s `DockPanelHost`/
`DockSheetHost`). `switchTo` sets `activeId = B`, `captureDue = A`. The user then pins/reorders on the desktop dock
while B is active and the phone is still not composed: each edit goes through `DockHub.setPins` ->
`WorkspaceManager.setPins` -> `pinSink`, which writes the edited list into the shared store and correctly mirrors it
onto B's own `dockPins` (since `activeId` is already B) - B's own state is fine. Later, the phone's home is composed
again, hooks reattach, and `applyActive()` runs: it sees `captureDue == A`, calls `hooks().captureHome()`, and that
call bakes the *current* shared store - B's just-edited pins, not A's - into **A's** `homeArrangement`. A's saved dock
is permanently overwritten with B's pins; the next time A is viewed its dock shows B's edited arrangement.

## Decision: a deferred capture uses the workspace's own already-tracked `dockPins`, not whatever the live store holds by then

`mirrorPins` (unconditionally called by every `setPins`, from either surface) already keeps each workspace's
`dockPins` field correctly tied to it at the moment of each edit - it mirrors into `s.activeId`, and `switchTo` flips
`activeId` to the entered workspace before any further edits land. So the workspace being left (`due`) never has its
`dockPins` touched again once it is no longer active; it is exactly the value the live store genuinely held for it
at switch time, independent of whatever later happens to the shared store. `applyActive()` now forces the captured
arrangement's `"dock"` field to that value instead of trusting the live capture's:

```kotlin
// Workspaces.kt
private fun withDock(arrangement: String, pins: List<DockItemRef>): String = runCatching {
    val o = org.json.JSONObject(arrangement)
    if (!o.has("dock")) return arrangement
    o.put("dock", org.json.JSONArray(HomeDockKeys.encodeAll(pins))).toString()
}.getOrDefault(arrangement)

fun applyActive() {
    ...
    if (due != null && hooks().ready) {
        val live = hooks().captureHome()
        val liveWidgets = hooks().captureWidgets()
        update { s -> s.copy(captureDue = null, workspaces = s.workspaces.map { w ->
            if (w.id != due) w
            else w.copy(
                homeArrangement = live?.let { withDock(it, w.dockPins) } ?: w.homeArrangement,
                widgets = liveWidgets ?: w.widgets,
            )
        }) }
        ...
```

`withDock` only overrides the `"dock"` key when the captured JSON already has one (matching the existing
`ProfileArrangements.withPin` pattern in the same module) and falls back to the untouched text on anything that
isn't that shape - a plain opaque string (as the existing WSP-12 tests use) or a parse failure pass through unchanged.
`HomeDockKeys` already lives in `feature-dock` and is already used by `DockLayer.kt`'s `AppWorkspaceHooks`/
`ProfileArrangements`, so this does not add a new dependency between modules. The pages/removed-set part of the
capture is untouched: that part of the assumption (nothing else writes the phone's actual home layout while its UI is
torn down) still holds, since there is no second live-layout surface, only a second live-*dock* surface.

## Verification

New test `WorkspaceTest.WSP_12_aSecondLiveDockSurfaceCannotFoldItsEditsIntoTheWorkspaceLeftWithoutACapture`
(`feature-dock/src/test/kotlin/com/bos/sphere/feature/dock/WorkspaceTest.kt`). Its fake hooks' `captureHome()` mirrors
the real `AppWorkspaceHooks.captureHome()` exactly: it always bakes one shared, mutable `liveDock` list, regardless of
`ready`. `pinSink` is wired the same way `DockPinBinding.ensure` wires it (write the shared store, then
`mirrorPins`), with no `ready` check - exactly reproducing the second surface. The test pins A, switches to B while
`ready == false` (`captureDue` becomes the default workspace), pins B (simulating the desktop dock editing while the
phone stays detached), then sets `ready = true` and calls `applyActive()`. It asserts the default workspace's saved
`homeArrangement` still decodes to A's own pin, never B's.

Revert-and-confirm, run from this session (`--offline` throughout):
1. With the fix in place: `./gradlew --offline :feature-dock:testDebugUnitTest --tests "com.bos.sphere.feature.dock.WorkspaceTest"` ->
   **BUILD SUCCESSFUL**, 20 tests, 0 failures.
2. Reverted the fix only (`git checkout -- feature-dock/src/main/kotlin/com/bos/sphere/feature/dock/Workspaces.kt`,
   keeping the new test): same command -> **FAILED**,
   `WSP_12_aSecondLiveDockSurfaceCannotFoldItsEditsIntoTheWorkspaceLeftWithoutACapture` fails with
   `java.lang.AssertionError` at the "saved pins are A's, not B's" assertion; 19 passed, 1 failed.
3. Restored the fix (re-applied the same diff): re-ran with `--rerun-tasks` -> **BUILD SUCCESSFUL**, 20 tests, 0
   failures, all freshly executed (not from cache).

Also ran the full `:feature-dock:testDebugUnitTest` suite (377 tests) with the fix in place: green except one
pre-existing, unrelated failure, `DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu` (a
dock icon's long-press menu assertion, nothing to do with workspaces or capture) - confirmed pre-existing by
stashing this change entirely (`git stash push -u`) and re-running just that test class against the unmodified tree,
where it fails identically.

## Not done

- Did not touch `switchTo`'s `!h.ready` branch itself; the fix is entirely in how `applyActive()` later trusts the
  deferred capture, which is the narrowest point that is actually wrong (the branch's own bookkeeping - `activeId`,
  `captureDue`, the profile-settings `plan` - is sound and untouched).
- Did not change `AppWorkspaceHooks.captureHome()` or `DockPinBinding`/`pinSink` in `app/.../DockLayer.kt`; the fix
  stays inside `feature-dock`, using the `HomeDockKeys` helpers that module already exposes, rather than making the
  app-layer hooks aware of `captureDue`.
- A related, separate question noticed but out of scope here: `WorkspaceHooks.onSwitched`'s own dock swap
  (`HomeDockKeys.forWorkspace(dockOf(homeArrangement), dockPins)`) prefers a workspace's *saved arrangement's* `dock`
  over its live `dockPins` field when both exist, so a workspace's own dock edits made while it was active but before
  its `homeArrangement` was last recaptured could, on some later switch, be shadowed by its own stale saved snapshot.
  This is a pre-existing property of `onSwitched`/`forWorkspace`, not something this fix introduces or changes, and is
  not the corruption the panel reported; left alone to keep this fix narrow.
- No device verification: this was found and fixed by reading `switchTo`/`applyActive`/`DockPinBinding` against each
  other, not from a reported field symptom, and it has not been reproduced on a real phone with a real second
  display attached.
