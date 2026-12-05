# The OTP heuristic's amount guard could not see its own longest word (wave 68)

Wave 68: a backlog manual review of `feature-launchpad` (never had one), focused on Timeline merging, the OTP heuristic,
group rule precedence, gestures and widget hosting, per this wave's remit.

## Problem

`NotificationClass.looksLikeOtp` (core-data, consumed by feature-launchpad's Comms categorization, STR-17) is supposed
to leave a 4-to-8-digit run alone when it is clearly an amount, not a code ("a run that follows a currency sign or a
currency word is an amount, not a code"). The guard looked at the 6 characters immediately before the digit run and
matched them against `(rs\.?|inr|usd|eur|₹|$|€|£|amount|amt)\s*$`.

The window was sized for the short symbols and abbreviations (`rs`, `inr`, `₹`, `$`, …), all 1–3 characters. But two of
the alternatives in that very regex are the words `amount` (6 letters) and `amt` (3 letters) used *without* a symbol.
`amount` plus even a single separating space (the normal case: "Amount: 123456", "Amount 123456 will be…") is already
7 characters, one more than the window holds — so the word the guard was explicitly written to recognise could, in
practice, never match once there was any space or punctuation after it. `amt` fits more often but still fails with a
colon or two spaces in between.

Reachable effect: a notification that states an amount using the word "amount" (no ₹/$/Rs prefix) and *also* contains
one of the OTP/verification words elsewhere in the same text (a plausible bank-SMS shape: amount-due line followed by
an unrelated "verification code" boilerplate sentence) got misclassified as Alerts' OTP case instead of being
recognised as an amount, because the one guard meant to rule that out silently could not see "amount" at all.

## Root cause

`core-data/src/main/kotlin/com/bos/sphere/core/data/NotificationClass.kt`, `looksLikeOtp` (previously around line 93):
the lookback window was a literal `6`, too short for the 6-letter word `amount` plus any separator before the digits.

## Decision

Widen the lookback window to 10 characters (`AMOUNT_LOOKBACK`, same file) — enough for `amount` plus a couple of
separating characters (": ", ". ", etc.), while still short enough that it only looks at the text immediately
preceding the digit run, not the whole message.

```kotlin
private val AMOUNT_BEFORE = Regex("(rs\\.?|inr|usd|eur|₹|\\$|€|£|amount|amt)\\s*$")
// Long enough for the longest word above ("amount", 6 chars) plus a separator before the digits (": ", ". ", etc.);
// the old 6-char window could only ever fit the short symbols and abbreviations, never "amount" itself with a space after it.
private const val AMOUNT_LOOKBACK = 10
```

and the one call site now reads from `m.range.first - AMOUNT_LOOKBACK` instead of the literal `6`.

## Verification

Added `W68_theAmountWordItselfNotOnlyASymbolOrAbbreviationGuardsAGenuineAmountFromLookingLikeAnOtp` to
`core-data/src/test/kotlin/com/bos/sphere/core/data/NotificationClassW53Test.kt`:

```kotlin
assertFalse(
    "a transaction amount, not a code",
    NotificationClass.looksLikeOtp("Amount 123456 will be debited. Your verification code is required to complete this transaction."),
)
```

Revert-and-confirm: with `AMOUNT_LOOKBACK` reverted to the old literal `6`, this test fails (the text is wrongly
classified as an OTP); restored, it passes. Full `:core-data:testDebugUnitTest` and `:feature-launchpad:testDebugUnitTest`
both green afterwards, including every other case in `STR_17_otpHeuristicIsConservative` (the short-symbol cases,
which already fit the old 6-char window, are unaffected by widening it).

## Not done

- The review covered Timeline merging (`CommsRead.merge`/`dropTwins` in feature-launchpad, and the flatten/next-alarm
  logic in `TimelineEventsUi.kt`), group-rule precedence (`GroupResolver`, consistent across `resolve`/`resolveAll`/
  `previewWinning`), the two-finger and per-row swipe gestures (`HubGestures.kt`, `LaunchpadReveal.kt`,
  `LaunchpadRows.kt` — the reveal gesture already guards cancellation correctly via `abandonDrag()` in a `finally`
  block) and the Widgets section's lifecycle handling (`PanelWidgets.kt`, `PanelWidgetsUi.kt` — availability is
  re-checked on `LifecycleResumeEffect`, correctly refreshing stale state across panel open/close). None of those
  turned up a confident, reachable bug, so nothing else was changed.
- `dropTwins`'s "newer wins" rule for two *live* duplicates relies on the live notification list always arriving
  sorted newest-first (true today, from `NotificationManager.kt`'s `sortedByDescending { it.timestamp }`); if that
  invariant ever breaks, the first-seen (not necessarily newest) live twin would stick. Not fixed because it is not
  reachable under the current producer; worth a comment or an explicit sort inside `dropTwins` if that invariant is
  ever relaxed.
- The `looksLikeOtp`/`OTP_WORDS` substring match for the bare word "code" (not word-boundaried, unlike the 3-letter
  words) can also match inside "barcode", "zip code" run together, "decode", etc. This is a pre-existing heuristic
  trade-off (favouring not missing a real OTP) rather than a logic defect, so it was left alone.
