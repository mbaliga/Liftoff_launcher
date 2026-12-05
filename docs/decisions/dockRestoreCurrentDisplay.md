# dockRestoreCurrentDisplay (wave 79): restoring a session on the desktop surface sent "current display" entries to the wrong display

Source: an adversarial review panel flagged a real, reachable bug in `feature-dock`'s dock/display-routing code
(`AppLauncher.restore`), the same area wave 76's `dockActionListCurrentDisplay.md` fixed a sibling bug in. This
session re-read the flagged code from scratch (`AppLauncher.kt`, `Sessions.kt`, `Groups.kt`, `LaunchRequest.kt`,
`DesktopDockProvider.kt`, `DockLayer.kt`) against `docs/Spec.md`'s WSP-09/WSP-10/EXT-03 and `docs/SPEC_STATUS.md`
before touching anything, rather than trusting the panel's description.

## What was wrong

`AppLauncher.kt:81-93` has two sibling functions that both turn a saved multi-app arrangement into a `GroupPlan`:

```kotlin
suspend fun runGroup(group: AppGroup, targetDisplay: Int? = null): GroupOutcome {
    val (w, h) = displaySize(targetDisplay ?: defaultDisplayId())
    val plan = GroupPlanner.plan(group, w, h, caps(), targetDisplay)
    return runPlan(group.name, plan)
}

suspend fun restore(session: Session): List<String> {
    val rp = SessionRestorer.plan(session, displays(), defaultDisplayId())
    runPlan(session.name, rp.plan)
    ...
}
```

`runGroup` takes `targetDisplay: Int?` - the display the caller (whichever dock surface is running) is actually
on - and threads it into `GroupPlanner.plan`, which (`Groups.kt:35`) stamps every member's `displayId` with it.
`restore` had no such parameter at all: there was no way for a caller that knows its own display, such as
`DesktopDockProvider` (it already has `state.displayId` in hand and passes it to `runGroup` two lines below, and to
`desktop.launchApp`), to tell a session restore which display it should land on.

`SessionRestorer.plan` (`Sessions.kt:38-55`, before this fix) only ever produced a `null` `displayId` for an entry
with no saved display: `var display: Int? = null` followed by an `if (e.displayId != null || e.displayName != null)`
guard that left `display` at `null` whenever neither was set. A `SessionEntry` with both `displayId` and
`displayName` null is exactly what `SessionRestorer.capture` (`Sessions.kt:24-32`) writes for a member that was on
"the current display" when the session was saved (`displayFor(i)` returns `null` for that case, per its own doc
comment on `capture`). A `null` `LaunchRequest.displayId` is not "whatever display the caller is showing on" -
`LaunchExecutor`/`LaunchResolver` (`LaunchRequest.kt:42`, `res.displayId?.let { opts.launchDisplayId = it }`) treat
it as "no explicit display", which the platform resolves to the device's actual system default display.

Reachable consequence (WSP-09/WSP-10, EXT-03): `DesktopDockProvider.kt:89` wires the dock panel's restore action as
`onRestore = { s -> scope.launch { launcher.restore(s) } }` - unlike the `onRunGroup` wiring two lines above it
(`onRunGroup = { g -> scope.launch { launcher.runGroup(g, state.displayId) } }`), it has no way to pass
`state.displayId` through, because `restore` never accepted it. Opening the dock panel on the desktop surface (an
external display, `state.displayId != 0`) and restoring a session whose entries were captured as "current display"
sent every one of those entries to the device's real default display (the phone's own screen) instead of the
desktop surface's own display - the opposite of what EXT-03's "focus and placement are per surface" intent and
WSP-09/WSP-10's "restore reopens apps where they were placed" promise. `DockLayer.kt:226`'s own restore call site
(`onRestore = { sess -> scope.launch { launcher.restore(sess) } }`) is the phone's home dock, where `displayId` is
always `0`, which already equals the system default - so the bug was invisible there, exactly the same shape as
wave 76's bug being invisible on the phone and only reachable on the desktop surface.

## Decision: give `restore` the same `targetDisplay` parameter `runGroup` already has, and thread it into every entry `SessionRestorer.plan` has no saved display for

The more robust of the two shapes the review suggested - threading the value into each produced
`LaunchRequest.displayId`, the way `GroupPlanner.plan` already does for groups - was chosen over simply replacing
the `defaultDisplayId` argument, because the two are not interchangeable: `defaultDisplayId` is also used to decide
whether a *matched, explicitly-saved* display equals the device's own default (`Sessions.kt`'s
`match.id.takeIf { it != defaultDisplayId }`), and an entry with a real saved placement must keep going to that
saved display even when restoring on a different surface - only an entry with *no* saved placement ("current
display" at capture time) should follow the restoring surface.

```kotlin
// Sessions.kt
fun plan(session: Session, connected: List<DisplayRef>, defaultDisplayId: Int = 0, targetDisplay: Int? = null): RestorePlan {
    val missing = LinkedHashMap<String, Int>()
    val steps = session.entries.map { e ->
        val display: Int? = if (e.displayId == null && e.displayName == null) targetDisplay
        else {
            val match = connected.firstOrNull { e.displayName != null && it.name == e.displayName }
                ?: connected.firstOrNull { e.displayName == null && it.id == e.displayId }
            if (match != null) match.id.takeIf { it != defaultDisplayId }
            else {
                val label = e.displayName ?: "display ${e.displayId}"
                missing.merge(label, 1, Int::plus)
                targetDisplay // not connected: falls back to the restoring surface's own display, not the system default
            }
        }
        LaunchRequest(e.target, displayId = display, bounds = e.bounds, placement = e.placement)
    }
    val report = missing.map { (label, n) -> "$label is not connected, so ${if (n == 1) "1 app" else "$n apps"} opened on this display" }
    return RestorePlan(GroupPlan(GroupMode.Bounds, steps, emptyList()), report)
}
```

```kotlin
// AppLauncher.kt
suspend fun restore(session: Session, targetDisplay: Int? = null): List<String> {
    val rp = SessionRestorer.plan(session, displays(), defaultDisplayId(), targetDisplay)
    ...
}
```

```kotlin
// DesktopDockProvider.kt - the only call site that had a display id to give and no way to pass it
onRestore = { s -> scope.launch { launcher.restore(s, state.displayId) } },
```

The "not connected" fallback (the `missing` branch) was changed to `targetDisplay` as well, for the same reason:
WSP-10's own wording is "falls back to the current display", and "current" means the restoring surface's display
when one is known, not unconditionally the system default. `DockLayer.kt:226`'s call site is left unchanged
(`restore(sess)`, `targetDisplay` defaults to `null`) - the phone's home dock has no distinct display id to pass
(implicit default `null` already resolves the same way display `0` always did), matching the existing
`defaultDisplayId()`-based behaviour exactly, so it needed no change, same as wave 76's phone-side call site.
`GroupPlanner.plan`/groups (`Groups.kt`) were not touched - they already took `targetDisplay` correctly; only the
session-restore path (`Sessions.kt`, `AppLauncher.restore`) lacked it.

## Verification

New test `GroupsTest.WSP_09_entryCapturedAsCurrentDisplayFollowsTheRestoringSurfaceNotTheSystemDefault`
(`core-launch/src/test/kotlin/com/bos/sphere/core/launch/GroupsTest.kt:79-85`), a plain JUnit test (no Robolectric
needed - `SessionRestorer.plan` takes no `Context`). It captures a two-member session where both members were on
"the current display" (`displayFor` always returns `null`), plans a restore with `defaultDisplayId = 0` (the
device's real default) and `targetDisplay = 2` (the desktop surface), and asserts every produced step's
`displayId` is `2`, not `null`/`0`.

Revert-and-confirm, run from this session (sandbox has no internet; every `gradle` run below used `--offline`,
all dependencies already cached; `local.properties` with `sdk.dir=/opt/android-sdk` was added locally to make the
Android Gradle plugin resolve at all - it is `.gitignore`d and not part of the change):

1. With the fix in place: `./gradlew --offline :core-launch:testDebugUnitTest --tests "com.bos.sphere.core.launch.GroupsTest"`
   -> **BUILD SUCCESSFUL**, all 13 tests in `GroupsTest` pass, including the new one.
2. Reverted the fix only (restored `Sessions.kt`'s `plan` to its original body - `var display: Int? = null` with
   the `if (e.displayId != null || e.displayName != null)` guard and no use of `targetDisplay` - keeping the new
   test, the new `targetDisplay` parameters, and the `DesktopDockProvider.kt`/`AppLauncher.kt` call-site changes in
   place): `./gradlew --offline :core-launch:testDebugUnitTest --tests "com.bos.sphere.core.launch.GroupsTest"`
   -> **FAILED**: `GroupsTest > WSP_09_entryCapturedAsCurrentDisplayFollowsTheRestoringSurfaceNotTheSystemDefault
   FAILED`, `java.lang.AssertionError at GroupsTest.kt:84` (`12 tests completed, 1 failed`) - the new test, and only
   it, catches the exact bug.
3. Restored the fix: reran the same target -> **BUILD SUCCESSFUL** again, all 13 tests pass.

Also ran the full `:core-launch:testDebugUnitTest` suite with the fix in place - green, no other test affected by
the new `targetDisplay` parameter's default (`null`, matching the old behaviour exactly for every existing call).
Also ran `:feature-dock:compileDebugKotlin` and `:app:compileDebugKotlin` to confirm both call sites
(`DesktopDockProvider.kt`, `DockLayer.kt`) still compile against the new `restore` signature - both
**BUILD SUCCESSFUL**. Also ran the full `:feature-dock:testDebugUnitTest` suite: 376 tests, 1 failure
(`DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu`), the same pre-existing, unrelated
flake wave 76's own verification already identified and excluded (a dock icon's reorder/replace long-press menu,
nothing to do with display routing or session restore).

## Not done

- No device verification that this exact scenario (restoring a saved session from the desktop surface's own dock
  panel) has been seen on a real second display, or that the resulting placement looks right there - found and
  fixed by reading `restore`'s wiring against `runGroup`'s own already-correct `targetDisplay` pattern and
  `core-launch`'s tested `SessionRestorer`/`GroupPlanner` contracts, not from a reported symptom. Everything above
  ran in the JVM unit-test/Robolectric sandbox, never on a device or emulator with a real external display.
- `SessionRestorer.capture`'s own display-matching order (name first, then id) and the "not connected" fallback
  text were left exactly as wave 6's audit already verified them (`SPEC_STATUS.md` WSP-10) - only *which* display a
  `null`/unmatched entry resolves to changed, not the matching or reporting logic itself.
- `GroupPlanner.plan` and its `targetDisplay` handling (`Groups.kt:34-45`) were read closely as the reference
  implementation for this fix but not changed - they were already correct, and the review stayed narrowly scoped to
  `restore`'s own missing parameter and the `SessionRestorer.plan` logic it drives.
- `DockLayer.kt`'s phone-side restore call site was read and confirmed unaffected (see Decision above) but left
  untouched, since passing an explicit `0` there would be a no-op identical to the existing default and outside
  this fix's narrow scope.
