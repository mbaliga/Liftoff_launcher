# hubPanelDismissLocal (wave 78): the pull-down Hub shade's "Dismiss" never dismissed anything

Source: `app/src/main/kotlin/com/bos/sphere/ui/` (the app module's own UI shell: Settings panes, `DesktopDockProvider.kt`,
`FocusDockRouting.kt`, `DockLayer.kt`, onboarding, device checks, and the rest of the ~41 files there) had never had a
dedicated manual review before this pass. Every file in that directory was read against `docs/Spec.md`,
`docs/SPEC_STATUS.md` and the call sites of its public functions/composables elsewhere in the repo, with extra
attention on parameter wiring between composables, state kept in two places that could drift, lifecycle/cleanup, and
the dock's focus/display routing (`FocusDockRouting.kt`, `DockLayer.kt`, `DesktopDockProvider.kt` - the caller
involved in wave 76's `dockActionListCurrentDisplay` bug). The dock/desktop wiring itself held up (`DesktopDockProvider`
and `DockLayer` both still pass their own `displayId` through to `onRunGroup`/`DockHost` correctly, and
`FocusDockRouting`'s one call site's hardcoded `editing = false` matches its own W45 comment). The one real,
reachable bug found was in `HubPanel.kt`, the pull-down notification Hub shown when no left page (Launchpad) is on.

## What was wrong

`HubPanel.kt`'s `HubNotificationRow` draws a "Dismiss" button for each row (`HubPanel.kt:148`), the same label STR-02
uses for the real Comms list's own dismiss action. But its handler (`HubPanel.kt:111`, before this fix) was:

```kotlin
onDismiss = { dismissedKeys += note.key },
```

`dismissedKeys` is a plain, unkeyed `remember { mutableStateOf(setOf<String>()) }` (`HubPanel.kt:60`) local to the
`HubPanel` composable. It never calls `NotificationProvider.dismiss(key)` - the function that actually exists for
this (`core-data/.../NotificationManager.kt:168`, `slot.current?.cancelNotification(key)`) and that the real Comms
list *does* call for the identical "Dismiss" action (`feature-launchpad/.../Launchpad.kt:392`,
`onDismissItem = { if (CommsOptions.clearFromShade.value) NotificationProvider.dismiss(it.key) }`).

Two consequences, both reachable in ordinary use, neither device-only:
1. Tapping "Dismiss" in the pull-down Hub never actually cancels the notification in the system (the Android shade,
   and the live `NotificationProvider.notifications` feed every other surface reads). The notification the user just
   "dismissed" is still there everywhere else.
2. `HubPanel` is only composed while the panel is open (`HomeScreen.kt:1418`,
   `if (hubFraction > 0.001f) { Box(...) { HubPanel(...) } }`); closing the panel (`hubOpen = false`) drops that
   whole subtree, disposing the `remember`ed `dismissedKeys`. The very next time the user pulls the Hub back down,
   `dismissedKeys` starts empty again and the "dismissed" notification is back - with no app restart, no
   configuration change, just the normal open/close of the panel.

So "Dismiss" in this one surface was, in effect, a no-op: it neither cleared the notification nor stayed hidden
past the next open of the panel it was tapped in.

## Decision: have the Hub shade's Dismiss call the same `NotificationProvider.dismiss` the Comms list already uses

```kotlin
// HubPanel.kt
HubNotificationRow(
    note, unread = note.key !in readKeys,
    onAction = { act -> scope.launch { runCatching { act() } } },
    // The label says "Dismiss", same as Comms: it must clear the notification in the system, not only hide
    // the row here. Without this the row came back the next time the panel opened (a fresh `dismissedKeys`).
    onDismiss = { dismissedKeys += note.key; NotificationProvider.dismiss(note.key) },
)
```

`dismissedKeys` is kept (it hides the row instantly in this frame, before the system's `onNotificationRemoved`
callback round-trips back into `NotificationProvider.notifications`); the added `NotificationProvider.dismiss` call
is what makes the dismissal real and permanent, matching STR-02's "Dismissing here dismisses in the system" and the
Comms list's own behaviour for the same label. No change to `CommsOptions.clearFromShade` gating here: that switch
(W42) is documented against the Comms *list*'s dismiss action specifically; the pull-down shade is the fallback
surface shown only while that list (Launchpad) is off, so its own Dismiss dismissing unconditionally is the
simpler, more honest reading of the one word on the button, and the smallest change that fixes the no-op.

## Verification

New test `HubPanelDismissTest.HOM_dismissInTheHubShadeAlsoCancelsTheRealNotification`
(`app/src/test/kotlin/com/bos/sphere/HubPanelDismissTest.kt`), a Robolectric Compose test. It builds a real
`SphereNotificationListener` (`Robolectric.buildService(...).create()`, exactly how the running app binds one in
`onCreate`), registers one active notification on it (`ShadowNotificationListenerService.addActiveNotification`),
publishes the same notification into `NotificationProvider`'s UI feed (`publishForTest`), renders `HubPanel(fraction
= 1f)`, taps the "Dismiss" button, and asserts the real listener's `getActiveNotifications()` no longer contains
it - i.e. that `cancelNotification` actually ran, not just that the row disappeared from the Compose tree.

Revert-and-confirm, run from this session (sandbox has no internet; every run below used
`./gradlew --offline`, all dependencies already cached):

1. With the fix in place: `./gradlew --offline :app:testDebugUnitTest --tests "com.bos.sphere.HubPanelDismissTest" --rerun-tasks`
   -> **BUILD SUCCESSFUL**, `HOM_dismissInTheHubShadeAlsoCancelsTheRealNotification` passes.
2. Reverted the fix only (`onDismiss = { dismissedKeys += note.key }`, test left in place):
   `./gradlew --offline :app:testDebugUnitTest --tests "com.bos.sphere.HubPanelDismissTest"`
   -> **FAILED**: `java.lang.AssertionError: the notification is gone from the real listener's active list
   expected:<[]> but was:<[-2|demo.pkg|1|null|0]>` - the exact bug (the fake system notification was never
   cancelled).
3. Restored the fix: reran the same test -> **BUILD SUCCESSFUL** again.

## A build-breaking, unrelated regression found along the way (not fixed here, out of this review's scope)

While getting `:app:testDebugUnitTest` to run at all, `:app:compileDebugKotlin` failed on
`app/src/main/kotlin/com/bos/sphere/HomeScreen.kt:1708` (a root-level file, not under `ui/`, out of this review's
assigned scope): `com.bos.sphere.feature.dock.AppActionList.build(...) { menuApp = null }` uses the old
trailing-lambda call form, which bound to `AppActionList.build`'s *actual* last parameter - but wave 76
(`dockActionListCurrentDisplay.md`, `91821297`) added a new last parameter, `current: Int`, after `onDone`. That
wave's own verification only ran `:feature-dock:testDebugUnitTest` and `:core-launch:testDebugUnitTest`, and never
built `:app`, so this call site's break (`Argument type mismatch: actual type is Function0<Unit>, but Int was
expected`) was never caught - the whole app module currently fails to compile from this one call site. This session
patched it locally and temporarily (`onDone = { menuApp = null }`, a named argument) only to get `:app`'s test task
running long enough to verify the fix above, then reverted that patch before finishing (`git status --short` at the
end of this session shows only `HubPanel.kt` modified and `HubPanelDismissTest.kt` added, nothing under
`HomeScreen.kt`). This break, and its correct fix, belong to the separate review of the root-level `com.bos.sphere`
files the task description called out explicitly - flagging it here only so it isn't lost.

## Not done

- No device verification: this was found and fixed by reading the dismiss wiring against the Comms list's own
  documented behaviour (STR-02) and `NotificationProvider`'s own API, not from a reported symptom, and the test
  above runs entirely in Robolectric.
- The other 40 files of `app/src/main/kotlin/com/bos/sphere/ui/` were read line by line (including the ones flagged
  as highest-risk: `FocusDockRouting.kt`, `DockLayer.kt`, `DesktopDockProvider.kt`, `DesktopSettingsPane.kt`,
  `SettingsCategories.kt`, `SettingsTabLayout.kt`, `HiddenAppsSettings.kt`, `ThemesUi.kt`, `DeviceChecksPane.kt`/
  `DeviceChecksStore.kt`/`DeviceProbe.kt`, `Onboarding.kt`, `SafeModeScreen.kt`, `SettingsReset.kt`,
  `PuckActionsPane.kt`, `LooksAndCalibrators.kt`, `HomeQuickSheet.kt`/`HomeQuickSheetCards.kt`,
  `PreviewSurfacesApp.kt`, `ProfilesUi.kt`) and their call sites cross-checked against `HomeScreen.kt`; no second bug
  was found inside this set. `DesktopSettingsPane.kt`'s `var bump by remember { mutableIntStateOf(0) }` is written
  but never incremented (identities don't refresh live if a display is plugged in while the pane stays open) - noted
  as a possible staleness nit, left alone since it is speculative hardening rather than a confirmed reachable bug
  with a clear reproduction, and outside this fix's narrow scope.
- The app-module compile break in `HomeScreen.kt` (see above) is real and currently blocks `:app:testDebugUnitTest`
  entirely until someone fixes that one call site; it is reported here but intentionally not fixed, since it is a
  root-level file outside this review's assigned directory.
