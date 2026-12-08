# dockRecentsProfileResolve (wave 84): the dock's recently-used dot could light up the wrong profile's icon

Source: the same adversarial `core-quality`/`core-signals` review pass as `sessionLedgerRace.md` (wave 84); the
finder assigned to `core-signals/.../Recents.kt` traced `UsageRecents.recents()`/`sightings()`'s only consumer
outside `core-data` into `feature-dock/DockHost.kt`.

## What was wrong

`UsageRecents.recents()`/`sightings()` return bare package names from `UsageStatsManager` - Android's usage events
carry no profile/user information at all. `DockHost.kt` turned those back into app keys with:

```kotlin
val keyByPackage = apps.groupBy { it.packageName }.mapValues { it.value.first().key } // before this fix
```

When the same package is installed in both the personal and work profile, `apps` contains two `AppEntry` rows
sharing one `packageName` but different `key` (the key includes `user.hashCode()`). `keyByPackage` always resolved
to whichever copy happened to be `.first()` in list order - a fixed, profile-arbitrary choice unrelated to which
profile's copy actually produced the usage event. `core-data/HomeRecents.kt`'s own `resolve()` was written to solve
exactly this ambiguity correctly (prefers the profile Liftoff itself most recently launched, falling back to
personal); `DockHost` went straight to `UsageRecents` on its own separate path and carried none of that logic, so the
two "recent apps" surfaces (Recents panel via `HomeRecents`, dock's recent dot via `DockHost`) could disagree about
which profile's icon is "recent" - the two surfaces docs/STR-14 says should be "ONE source."

Failure scenario: the same package is installed in both profiles; the user opens only the personal copy. The dock's
"recently used" dot lights up the **work** copy's icon (because it happened to be first in the grouped list) while
the Recents panel correctly shows the personal copy as recent.

## Decision: give `DockHost` the same resolve logic `HomeRecents` already uses

```kotlin
object DockPackageKeys {
    fun resolve(apps: List<AppEntry>, sessionUsed: Set<String>, selfUser: Int): Map<String, String> =
        apps.groupBy { it.packageName }.mapValues { (_, dupes) ->
            dupes.firstOrNull { it.key in sessionUsed }?.key
                ?: dupes.firstOrNull { it.user.hashCode() == selfUser }?.key
                ?: dupes.first().key
        }
}
```

`DockHost.kt`'s `keyByPackage` now calls `DockPackageKeys.resolve` instead of the old `groupBy(...).first()` - prefer
the copy this session actually launched, else the personal-profile copy, else the first, mirroring
`HomeRecents.resolve`'s own tie-break.

## Verification

New test file `DockPackageKeysTest.kt` (`feature-dock/src/test/kotlin/com/bos/sphere/feature/dock/`), three tests:
a duplicate package resolves to the personal copy by default; a duplicate package resolves to whichever copy this
session actually launched (overriding the personal fallback); a normal single-profile package resolves unchanged.

Revert-and-confirm, done twice (fixing agent, then an independent agent from scratch):
1. With the fix: all 3 new tests pass.
2. Reverted only `DockPackageKeys.resolve`'s body (back to `groupBy(...).first()`): 2 of 3 failed with
   `ComparisonFailure` - the two profile-ambiguity cases (the single-profile test still passed, as expected).
3. Restored the fix: all 3 pass again.

One unrelated pre-existing failure in the full `:feature-dock:testDebugUnitTest` suite
(`DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu`, a long-press context-menu UI
assertion) was confirmed, via a tagged `git stash` round-trip, to fail identically on the unmodified branch - it
predates this change and is not a regression from it.

## Not done

- No device verification: found by reading `UsageRecents`'s profile-blind package names against `HomeRecents`'s own
  disambiguation logic, not from a reported symptom. All tests are plain JVM/Robolectric unit tests.
