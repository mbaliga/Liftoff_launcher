# hubDismissMarkRead (wave 83): the Hub shade's Dismiss cleared the shade but never marked the notification read

Source: an adversarial deep pass over the notification/Hub/Comms sync area (`core-data/.../NotificationManager.kt`,
`core-data/.../LaunchpadRules.kt`, `feature-grid/.../HomeBadges.kt`, `app/.../ui/HubPanel.kt`, and every surface that
reads `LaunchpadSettings.readKeys`), picked after the dock/display-routing area (waves 80-82) was found exhausted.
`HubNotification.unread` is hardcoded `true` at creation (`NotificationManager.kt:304`) and never updated; the real
"has this been read" state lives in `LaunchpadSettings.readKeys` (`LaunchpadRules.kt:540`), written only through
`LaunchpadSettings.markRead(key)` (`LaunchpadRules.kt:584`). Every read-state consumer checked against that source -
`HubPanel.kt`'s own unread dot (`note.key !in readKeys`, already correct), `CommsRead`, `GroupedView.priorityWaiting`/
`priorityAccent`, `WaitingIndicator` - derives from `readKeys` correctly. `HubPanel.kt`'s Dismiss action did not.

## What was wrong

`HubPanel.kt`'s Dismiss handler (wave 78's own fix, `hubPanelDismissLocal.md`) called `NotificationProvider.dismiss`
so the notification is actually cancelled in the system, but never called `LaunchpadSettings.markRead`:

```kotlin
onDismiss = { dismissedKeys += note.key; NotificationProvider.dismiss(note.key) },
```

Comms' own "Dismiss" contract (W32, the same label, the same action name) is read-then-clear, not clear-alone - every
other dismiss-shaped action in the app marks a notification read before or as part of clearing it, and
`NotificationHistory`'s persisted `read` flag (written only by `markRead`) is what `CommsRead.merge` falls back to
once a notification drops out of the live feed. Skipping `markRead` left two reachable, non-device-specific gaps:

1. If the same notification key reappeared in the live feed before the system fully cancelled it (or a near-identical
   notification posted again with the same key), the Hub shade would show it as unread again, when the user had just
   dismissed it.
2. Once a dismissed notification aged out of the live feed, `NotificationHistory`'s own persisted record for it kept
   `read = false` forever (`markRead`'s call to `NotificationHistory.markRead(key)` never ran), so Comms' history view
   would show a notification the user had explicitly dismissed as permanently unread.

## Decision: have the Hub shade's Dismiss call `LaunchpadSettings.markRead`, same as Comms' own Dismiss contract

```kotlin
// HubPanel.kt
onDismiss = {
    dismissedKeys += note.key
    // W32 (Comms' own Dismiss contract): dismiss = mark as read + clear the shade, not just clear it.
    com.bos.sphere.core.data.LaunchpadSettings.markRead(note.key)
    NotificationProvider.dismiss(note.key)
},
```

This also makes the Hub shade's Dismiss consistent with `badgeCountReadKeys.md` (wave 83, same pass): both now agree
that `readKeys`, not `HubNotification.unread`, is the single source of truth for "has this been read."

## Verification

Extended the existing `HubPanelDismissTest.HOM_dismissInTheHubShadeAlsoCancelsTheRealNotification`
(`app/src/test/kotlin/com/bos/sphere/HubPanelDismissTest.kt`) with an assertion that the dismissed key is in
`LaunchpadSettings.readKeys.value` after the Dismiss tap.

Revert-and-confirm, run from this session (`./gradlew --offline`, all dependencies already cached):

1. With the fix in place: `./gradlew --offline :app:testDebugUnitTest --tests "com.bos.sphere.HubPanelDismissTest" --rerun-tasks`
   -> **BUILD SUCCESSFUL**.
2. Reverted the fix only (back to wave 78's `onDismiss = { dismissedKeys += note.key; NotificationProvider.dismiss(note.key) }`,
   test left in place) -> **FAILED**: `java.lang.AssertionError: dismissing from the Hub also marks it read, same as
   Comms' own Dismiss (W32)` at `HubPanelDismissTest.kt:59` - the exact bug.
3. Restored the fix: reran the same test -> **BUILD SUCCESSFUL** again.

## Not done

- No device verification: found by reading the dismiss wiring against Comms' own documented Dismiss contract (W32)
  and `LaunchpadSettings`'/`NotificationHistory`'s own APIs, not from a reported symptom. The test runs entirely in
  Robolectric.
- Two dispatched fix-agents for this same finding (via the Workflow tool) both declined to apply a fix after a stray
  piece of relayed conversation context ("move to a different area") was misread as a conflicting instruction; this
  fix was applied directly in this session instead of through that pipeline, so it has not had an independent
  second-agent revert-and-confirm pass - the cycle above was done solely by the author of the fix.
