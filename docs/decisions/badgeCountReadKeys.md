# badgeCountReadKeys (wave 83): app-icon badge counts never went down when a notification was read

Source: the same adversarial deep pass over the notification/Hub/Comms sync area as `hubDismissMarkRead.md`. Every
unread-state consumer in the app checks `LaunchpadSettings.readKeys` - the one field `LaunchpadSettings.markRead`
actually writes - except `HomeBadges.kt`'s app-icon badge count, which read `HubNotification.unread` instead.
`HubNotification.unread` is hardcoded `true` at creation (`core-data/.../NotificationManager.kt:304`) and never
updated anywhere in the codebase; it is not a live field, it is a constant.

## What was wrong

`feature-grid/.../HomeBadges.kt`'s `BadgeFeed.badges` (used by `BadgedAppIcon` to draw the red dot/count on a home
screen icon) computed its map straight from the raw notification feed:

```kotlin
val badges: StateFlow<Map<String, Badge>> = NotificationProvider.notifications
    .map { Badges.compute(Badges.forHub(it)) }
    .stateIn(scope, SharingStarted.Eagerly, emptyMap())
```

`Badges.forHub` (`core-catalog/.../Badges.kt`) built each `NoteRef`'s `unread` from `HubNotification.unread`, and
`Badges.compute` counts only `NoteRef`s with `unread == true`. Since `unread` is always `true`, every notification
still present in the live feed counted toward the badge regardless of whether the user had already read it in
Comms, the Hub shade's unread dot, or anywhere else - the app-icon badge count could only grow or stay flat while a
notification was live, never shrink from a user reading it, and would only clear once every notification for that
app was fully dismissed/cancelled. This is reachable in ordinary use: open an app's notifications in Comms (which
marks them read via `LaunchpadSettings.markRead`), and the home screen icon still shows the old, now-stale count.

## Decision: have `Badges.forHub` take `readKeys` and derive `unread` from it, same as every other indicator

```kotlin
// core-catalog/.../Badges.kt
fun forHub(list: List<HubNotification>, profileId: Int? = null, readKeys: Set<String> = emptySet()): List<NoteRef> =
    list.map { NoteRef(it.packageName, it.key !in readKeys, it.isOngoing, profileId ?: it.profileId) }
```

```kotlin
// feature-grid/.../HomeBadges.kt
val badges: StateFlow<Map<String, Badge>> = kotlinx.coroutines.flow.combine(
    NotificationProvider.notifications,
    com.bos.sphere.core.data.LaunchpadSettings.readKeys,
) { notes, readKeys -> Badges.compute(Badges.forHub(notes, readKeys = readKeys)) }
    .stateIn(scope, SharingStarted.Eagerly, emptyMap())
```

`readKeys` defaults to empty (every notification counts as unread) so the existing `core-catalog` test call site
(`HomeBehaviourTest`'s pre-existing `Badges.forHub(feed)` calls, which never pass `readKeys`) keeps its prior
behaviour unchanged - this is purely additive at the `Badges` layer; only `HomeBadges.kt`'s `BadgeFeed` actually
wires the real `readKeys` source through.

## Verification

New test `HomeBehaviourTest.HOM_09_readNotificationsDoNotCountTowardTheBadge`
(`core-catalog/src/test/kotlin/com/bos/sphere/core/catalog/HomeBehaviourTest.kt`): two notifications for the same
package/profile, one key marked read; asserts the badge count is 1, not 2.

Revert-and-confirm, run from this session (`./gradlew --offline`, all dependencies already cached, sequentially -
concurrent gradle invocations in this sandbox corrupted each other's compile/configuration cache and produced
spurious unrelated failures; every run below was isolated):

1. With the fix in place: `./gradlew --offline :core-catalog:testDebugUnitTest --tests
   "com.bos.sphere.core.catalog.HomeBehaviourTest" --rerun-tasks` -> **BUILD SUCCESSFUL**.
2. Reverted the fix only (`Badges.forHub` back to reading `it.unread`, `HomeBadges.kt`'s `BadgeFeed.badges` back to
   the single-source `.map` over `NotificationProvider.notifications` alone, test left in place) -> **FAILED**:
   `java.lang.AssertionError` at `HomeBehaviourTest.kt:38` - the exact bug (both notifications still counted).
3. Restored the fix: reran the same test -> **BUILD SUCCESSFUL** again.

`:core-catalog`'s full `HomeBehaviourTest` suite (10 tests) and `:app:testDebugUnitTest`'s `HubPanelDismissTest`
(exercises `HomeBadges.kt`'s sibling fix, `hubDismissMarkRead.md`) both stayed green throughout.

## Not done

- No device verification: found by reading every unread-state consumer in the notification/Hub/Comms area against
  `LaunchpadSettings.readKeys`, not from a reported symptom. The test is a plain JVM unit test, no Compose/Robolectric
  needed since the bug is entirely in `Badges`'s pure computation.
- The dispatched fix-agent for this finding (via the Workflow tool) declined to apply a fix after a stray piece of
  relayed conversation context ("move to a different area") was misread as a conflicting instruction; this fix was
  applied directly in this session instead of through that pipeline, so it has not had an independent second-agent
  revert-and-confirm pass - the cycle above was done solely by the author of the fix.
- `BadgedAppIcon`'s rendering itself (the Compose side that reads `BadgeFeed.badges` and draws the dot) was not
  separately tested; the fix is entirely in the `StateFlow` computation it reads from, which the test above covers
  directly.
