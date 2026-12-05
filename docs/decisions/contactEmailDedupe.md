# A contact's second email could be silently dropped by the phone-number dedupe (wave 76)

Wave 76: a backlog manual review of `core-data` (never had a full dedicated review before; its only prior fix was the
narrow wave-68 OTP lookback, ce5e5ca0), reading every production source file and cross-checking the public API's call
sites across the repo.

## Problem

`ContactSource.load()` (Radar's contact search and the "recent" / "starred" browse list, STR-13's `ContactDirectory`
behind it) reads a contact's phone numbers and email addresses through one shared helper, `multi()`, which dedupes
each contact's values before building the `ContactHit`. The dedupe was written for phone numbers: the same number
written in two formats ("+1 (555) 123-4567" and "5551234567") should collapse to one entry, so it compared values
by their digits-only form as well as by exact string equality.

`multi()` is called twice in `load()`: once for `CommonDataKinds.Phone.NUMBER` and once, with the exact same dedupe
logic, for `CommonDataKinds.Email.ADDRESS`. Digits-only comparison makes no sense for an email address, but nothing
stopped it from being applied there too.

Reachable effect: a contact with two different, real email addresses that happen to share a run of digits anywhere
in them — a year, an employee id, a numbered alias (`jane2020@gmail.com` and `jane2020@work.com`, or
`alex99@company.com` and `alex99@gmail.com`) — had its second email silently discarded by `multi()`'s dedupe check,
because `digits("jane2020@gmail.com") == digits("jane2020@work.com")` ("2020" either way). `ContactHit.emails` then
held only one of the two real addresses, so Radar's contact search, the "Email" row and
`ContactActions.intentFor(Channel.Email, hit)` (which uses `emails.firstOrNull()`) could only ever reach whichever
address query order happened to return first.

## Root cause

`core-data/src/main/kotlin/com/bos/sphere/core/data/Contacts.kt`, `ContactSource.multi()` (previously no `byDigits`
parameter): its dedupe test, `it == v || (d.isNotEmpty() && ContactLogic.digits(it) == d)`, applied the
digits-equality branch unconditionally, even though `multi()` is shared by the phone and the email query in `load()`.

## Decision

Give the dedupe test a `byDigits` flag so only the phone-number call opts into digit-folding; a plain, pure helper
carries the rule so it is directly testable:

```kotlin
/**
 * Whether [a] and [b] are the same value for deduping a multi-value contact field. [byDigits] (phone numbers only)
 * also matches different formats of the same number ("+1 (555) 123-4567" and "5551234567"); for anything else
 * (email addresses) only an exact match counts, so two different emails that happen to share a digit run
 * (e.g. "jane2020@gmail.com" and "jane2020@work.com") are never treated as duplicates of each other.
 */
fun sameValue(a: String, b: String, byDigits: Boolean): Boolean {
    if (a == b) return true
    if (!byDigits) return false
    val da = digits(a)
    return da.isNotEmpty() && da == digits(b)
}
```

`multi()` takes the same `byDigits` parameter and calls `ContactLogic.sameValue(it, v, byDigits)` instead of its own
inline check; `load()` passes `byDigits = true` for the phone query and `byDigits = false` for the email query.

## Verification

Added `sameValueDigitDedupeIsPhoneOnly` to `core-data/src/test/kotlin/com/bos/sphere/core/data/ContactActionsTest.kt`:

```kotlin
// Two different formats of the same phone number: still one number.
assertTrue(ContactLogic.sameValue("(555) 123-4567", "555-123-4567", byDigits = true))
// Two distinct emails sharing only a digit run must stay distinct: only exact equality dedupes an email.
assertFalse(ContactLogic.sameValue("jane2020@gmail.com", "jane2020@work.com", byDigits = false))
assertTrue(ContactLogic.sameValue("jane2020@gmail.com", "jane2020@gmail.com", byDigits = false))
```

Revert-and-confirm, run with `./gradlew :core-data:testDebugUnitTest --tests "com.bos.sphere.core.data.ContactActionsTest"`
(Android SDK at `/opt/android-sdk`; `ANDROID_HOME` exported and `local.properties` pointed at it to get the module to
configure at all):

- Fix applied: `BUILD SUCCESSFUL` (4 tests completed, 0 failed).
- Fix reverted (`sameValue` restored to the old unconditional-digits check), test kept as is: `BUILD FAILED` —
  `ContactActionsTest > sameValueDigitDedupeIsPhoneOnly FAILED, java.lang.AssertionError at ContactActionsTest.kt:39`
  (the `assertFalse` on the two distinct emails), 4 tests completed, 1 failed.
- Fix restored: `BUILD SUCCESSFUL` again (4 tests completed, 0 failed).

Then the whole module's suite, `./gradlew :core-data:testDebugUnitTest` with no `--tests` filter, with the fix in
place: `BUILD SUCCESSFUL`, nothing else regressed.

## Not done

- No device or Robolectric verification: `ContactSource.multi()` itself (the `ContentResolver` query and the loop
  around it) is Android-only and not exercised by any existing test in this module (`ContactActionsTest` only covers
  the pure `ContactLogic` helpers, as it did before this fix); the fix is proven at the `ContactLogic.sameValue` level
  that `multi()` now delegates to, not by driving a real or faked `ContactsContract` query end to end. The call sites
  (`ContactSource.load`, used by `recent`/`byIds`/`search`) were read and are a one-line parameter change each, not
  re-verified against a live contacts provider.
- The rest of the module was read carefully (every production file under `core-data/src/main`) looking for other
  reachable logic bugs, cross-checked against `docs/SPEC_STATUS.md`, the existing `docs/decisions/` records (in
  particular wave 68's `otpAmountLookback.md`, whose own "Not done" items — `dropTwins`'s reliance on
  `NotificationManager`'s sort order, and the bare `"code"` substring match in the OTP heuristic — were re-read and
  left as that wave decided, since nothing changed under them) and the call sites of `core-data`'s public API in
  `app/`, `feature-search/` and `feature-sphere/`. One other latent inconsistency was found and considered, not
  fixed: `LaunchpadViewBuilder.build`'s "which apps are on a digest" set (`digestApps`, built with a plain `filter`
  over every `AppPolicy`) can disagree with `DeliveryLogic.policyFor`'s "last policy for this package wins" rule if
  the `policies` list ever holds two entries for the same package — only reachable through an imported/restored state
  file that already has such a duplicate (`LaunchpadSettings.replacePolicies` does not dedupe, unlike the live
  `setPolicy` edit path, which always does), never through ordinary use of the app on one device. Left alone as not
  reachable under normal operation, not as a confirmed non-issue.
