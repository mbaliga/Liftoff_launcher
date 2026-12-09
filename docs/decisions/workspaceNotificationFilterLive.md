# workspaceNotificationFilterLive (wave 84): editing the active workspace's calm-centre filter had no effect until a switch

Source: the same adversarial `core-quality`/`core-signals` review pass as `sessionLedgerRace.md` (wave 84); the
finder assigned to `core-signals/.../NotificationAndMedia.kt` traced `NotificationSignals.setScope`'s one real
caller path back through `AppWorkspaceHooks.applyNotificationScope` into `feature-dock`'s `Workspaces.kt`.

## What was wrong

`WorkspaceManager.setNotificationApps(id, apps)` only persisted the setting:

```kotlin
update(id) { it.copy(notificationApps = apps) } // Workspaces.kt, before this fix
```

It never called `hooks().applyNotificationScope(apps)` - the only path (via `AppWorkspaceHooks.applyNotificationScope`
-> `NotificationSignals.setScope` -> `NotificationProvider.displayFilter`) that actually narrows the *live*
notification feed. That live push only happened in `switchTo()` and `applyActive()` - i.e. on a workspace switch or
process start. `docs/Spec.md` (WSP-08) says the notification feed "is narrowed to those packages while [the
workspace] is active," which reads as "reflects the current setting at all times while active," not only at the
moment of switching in.

Failure scenario: the user is already in workspace W (active). From Settings they open "What the calm centre shows"
and pick "Only apps I choose", selecting `com.chat`. `Workspace(W).notificationApps` becomes `{"com.chat"}`, but
`NotificationProvider.displayFilter.value` is still `null` - the calm-centre feed keeps showing every app's
notifications, contradicting the setting the user just confirmed, until they switch to another workspace and back
(or restart). The same gap applies to "Apps of a group" and "All apps" (clearing the filter).

## Decision: push the live scope immediately when the edited workspace is the active one

```kotlin
fun setNotificationApps(id: String, apps: Set<String>?) {
    update(id) { it.copy(notificationApps = apps) }
    if (id == current.activeId) hooks().applyNotificationScope(apps)
}
```

Editing a non-active workspace's filter (and every other existing caller) is unaffected - the live push only fires
when the edit targets the workspace currently on screen.

## Verification

New test `WorkspaceTest.WSP_08_editingTheActiveWorkspacesNotificationFilterUpdatesTheLiveScopeImmediately`
(`feature-dock/src/test/kotlin/com/bos/sphere/feature/dock/WorkspaceTest.kt`): verifies (a) setting/clearing the
filter on the active workspace immediately updates `hooks.scope`, and (b) editing a non-active workspace's filter
leaves the live scope untouched.

Revert-and-confirm, done twice (fixing agent, then an independent agent from scratch):
1. With the fix: full `WorkspaceTest` suite (22 tests) passes.
2. Reverted only the `Workspaces.kt` production change (test kept): **FAILED** -
   `assertEquals(setOf("com.chat"), hooks.scope)` - `expected:<[com.chat]> but was:<null>`, the exact bug.
3. Restored the fix: all 22 tests pass again.

## Not done

- No device verification: found by reading `setNotificationApps` against `applyNotificationScope`'s one real call
  path and WSP-08's spec wording, not from a reported symptom. The test is a plain JVM unit test.
