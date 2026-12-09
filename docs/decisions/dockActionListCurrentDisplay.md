# dockActionListCurrentDisplay (wave 76): the desktop dock's "Open on..." menu never knew which display it was on

Source: `core-launch` had never had a manual review before this pass. A background agent read every file under
`core-launch/src/main` against its own tests and docs/Spec.md's WSP-01 to WSP-06 and EXT-07, then cross-checked
every call site of its public API across the repo (`AppLauncher`, `LaunchMenus`, `AppActionList`, `DockAppOptions`,
`DockHost`, `DesktopDockProvider`, `SessionRestorer`, `GroupPlanner`). `core-launch`'s own resolver, planner and
session-restore logic held up against every hand-worked case; the one real, reachable bug was in how a caller
outside the module supplies the "current display" value that `core-launch`'s own `LaunchResolver.offeredDisplays`
correctly takes as an explicit parameter.

## What was wrong

`LaunchResolver.offeredDisplays(caps, current)` (`core-launch/src/main/.../LaunchRequest.kt`) is written and tested
correctly: given the display the UI is actually showing on, it returns every *other* hosting display, by name,
per WSP-02/EXT-07. `LaunchMenusTest.EXT_07_fromEitherDisplayTheOtherOneIsOfferedByName` proves this directly with
`current = 2` (the desktop surface) as well as `current = 0` (the phone).

The bug is in `AppActionList.build` (`feature-dock/src/main/.../AppActionList.kt:16-18`), the function that actually
builds an app's "Open on <display>" / "Open beside" menu: it never accepted the current display from its caller,
it always recomputed `val current = launcher.defaultDisplayId()` - the device's *system default* display, not
"the display this particular menu is being shown on". `AppLauncher` has no way to know which display any given UI
surface is on; only the caller does.

`DockHost` is instantiated once per display (`displayId: Int = 0` is one of its own parameters, DCK-07) and is used
both for the phone's home dock (`displayId = 0`, where the bug is invisible since current already equals the
default) and, via `DesktopDockProvider`, for the desktop surface's own dock on the external display
(`displayId = state.displayId`, e.g. `2`). But `DockHost`'s long-press menu wiring
(`DockHost.kt:260`, `itemExtras = { item -> DockAppOptions.entries(context, launcher, manager, ...) }`) dropped its
own `displayId` on the floor, and `DockAppOptions.entries` (`DockAppOptions.kt:34`) called
`AppActionList.build(launcher, manager, app)` with no display context either.

Reachable consequence (EXT-07): long-pressing an app icon in the dock rail *on the desktop surface's own display*
showed "Open on display 2" (offering to open the app on the very display already on screen - the display id is
never excluded, since `offeredDisplays` excludes `current` and `current` was wrongly 0) and never offered
"Open on phone" (display 0 is wrongly treated as the current display and excluded). The same menu reached from the
phone's dock was unaffected only because the phone's display id happens to equal the default.

## Decision: thread the real current display through the three wrapper functions that core-launch's resolver already expects

```kotlin
// AppActionList.kt
fun build(
    launcher: AppLauncher, manager: WorkspaceManager, app: AppEntry, source: Rect? = null, onDone: () -> Unit = {},
    caps: LaunchCaps = launcher.caps(), current: Int = launcher.defaultDisplayId(),
): List<AppAction> { /* uses `current`/`caps` instead of recomputing them */ }
```

```kotlin
// DockAppOptions.kt
suspend fun entries(context: Context, launcher: AppLauncher, manager: WorkspaceManager, app: AppEntry?, displayId: Int = 0): List<DockMenuEntry> {
    // ...
    val open = ... AppActionList.build(launcher, manager, app, current = displayId) ...
}
```

```kotlin
// DockHost.kt
itemExtras = { item -> DockAppOptions.entries(context, launcher, manager, byKey[item.ref.id].takeIf { ... }, displayId) },
```

`DockHost`'s own `displayId` parameter (already correctly set per instance) now reaches the action-list builder
instead of being dropped. The phone's dock (`displayId = 0`, the default) behaves exactly as before; only the
desktop dock's menu changes. `core-launch`'s own `LaunchResolver`/`LaunchMenus` code is untouched - it was already
correct and already took `current` as an explicit parameter.

## Verification

New test `DockExtUiTest.EXT_07_theDesktopDocksOwnActionListOffersTheOtherDisplayNotItself`
(`feature-dock/src/test/kotlin/com/bos/sphere/feature/dock/DockExtUiTest.kt`), a Robolectric test (plain JUnit
cannot construct `AppLauncher`, which needs a real `Context`). It builds the action list twice with two displays
that don't exist on the test device (ids 5 and 6, so "Open on <display>" always falls back to literal
`"display <id>"` text regardless of host): once with `current = 5`, asserting display 6 is offered and 5 is not;
once with `current = 6`, asserting the offer flips. This isolates exactly the wiring under test from the real
device's own display configuration.

Revert-and-confirm, run from this session:
1. With the fix in place: `./gradlew :feature-dock:testDebugUnitTest --tests "com.bos.sphere.feature.dock.DockExtUiTest"` -> **BUILD SUCCESSFUL**, `EXT_07_theDesktopDocksOwnActionListOffersTheOtherDisplayNotItself` passes.
2. Reverted the fix only (restored `val caps = launcher.caps()` / `val current = launcher.defaultDisplayId()`
   unconditionally inside `AppActionList.build`, keeping the new test and the new parameters in place):
   `./gradlew :feature-dock:testDebugUnitTest --tests "com.bos.sphere.feature.dock.DockExtUiTest.EXT_07_theDesktopDocksOwnActionListOffersTheOtherDisplayNotItself"`
   -> **FAILED**, `java.lang.AssertionError` (the "offer the other display" assertion), confirming the test catches
   the exact bug.
3. Restored the fix: reran the same `DockExtUiTest` target -> **BUILD SUCCESSFUL** again.

Also ran `:core-launch:testDebugUnitTest` (untouched by this fix) - green, and the full
`:feature-dock:testDebugUnitTest` suite, which is green except one pre-existing, unrelated flake
(`DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu`, a dock icon's reorder/replace
menu, nothing to do with displays) that reproduces identically whether or not this change or its new test is
present - confirmed by re-running the full suite with the new test `@Ignore`d.

## Not done

- `core-launch`'s own files (`Groups.kt`, `LaunchExecutor.kt`, `LaunchRequest.kt`, `Sessions.kt`,
  `SpikeResults.kt`) were read line by line against `docs/Spec.md` (WSP-01 to WSP-12) and their own tests, including
  hand-worked arithmetic for every `GroupLayout.Tile.rects` case, the retry logic in `GroupRunner.run`, the
  name-then-id display matching in `SessionRestorer.plan` (deliberately name-first, with id-fallback existing only
  for pre-`displayName`-field session JSON - confirmed via `WorkspaceJson.kt`'s `optStringOrNull`), and the
  cross-profile launch path in `LaunchExecutor.start()` (its one known gap, a beside-launch on another profile
  opening the personal-profile copy, is already documented against WSP-03 in `SPEC_STATUS.md`). No second bug was
  found inside the module itself; the one found here is in a call site's use of the module's API.
- `AppActionList.runDirect` and `AppActionList.pickerChoices` (Radar's direct-run and picker paths) have the same
  `current = launcher.defaultDisplayId()` pattern, but every call site of both is on the phone's home surface only
  (`HomeScreen.kt`), where that default is already correct - left alone as not reachable, to avoid unrelated
  cleanup beyond this bug's scope.
- No device verification that this exact desktop-dock long-press scenario has been seen in the field, or that the
  resulting menu looks right on a real second display - found and fixed by reading the wiring against
  `core-launch`'s own tested contract for `current`, not from a reported symptom.
