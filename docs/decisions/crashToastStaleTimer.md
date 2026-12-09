# crashToastStaleTimer (wave 75): a second "copied" toast could get hidden early by the first one's own timer

Source: the same backlog-survey-driven review wave. `crash-recovery` (the vendored crash-recovery screen) had
never had a manual review of its first-party patches before this pass.

## What was wrong

`CrashRecoveryActivity.showToast()` scheduled its fade-out via a plain `toast.postDelayed({...}, 1600)` inside the
fade-in's `withEndAction`, with nothing to invalidate that schedule if `showToast` was called again before it
fired. Calling it twice in quick succession - tap Copy, then tap Email/Save/WhatsApp, or Copy twice, within about
1.8 seconds - left two independent dismiss timers pending. The first call's stale timer fired and faded the pill
to invisible on behalf of the second message, cutting its visible time short instead of letting it run its own
~1.8s. A classic stale-deferred-callback bug, on the one screen whose entire purpose is to look trustworthy right
after a crash.

## Decision: a token, bumped on every call, carried by each scheduled dismiss

A private `toastToken` counter is bumped on every `showToast()` call; each scheduled dismiss captures its own
token value at schedule time and only fades out if `toastToken` still equals that value when it fires. A stale
dismiss from an earlier call becomes a harmless no-op once a newer call has taken over the pill.

## Verification

New test `CrashRecoveryIntegrationTest.NFR_17_aSecondToastIsNotHiddenEarlyByAnEarlierOnesTimer` (added here, the
established place this repo Robolectric-tests `CrashRecoveryActivity` directly - the vendored module itself has
no Android test dependencies by design). It drives the private `showToast` method via reflection twice, 300ms
apart, advances the main looper past the first call's own ~1800ms deadline but before the second's, and asserts
the toast is still fully visible (`alpha == 1f`).

Confirmed failing (`alpha == 0f` at that point) with the token/guard removed, passing again once restored - done
twice independently (once by the reviewing agent, once again by a separate verifying agent, both reproducing the
identical assertion failure). Full `:crash-recovery:testDebugUnitTest` and the relevant slice of
`:app:testDebugUnitTest` are green.

## Not done

- `CrashRecoveryActivity.glitch()`'s crash-mark micro-animation has the same "independent deferred chain" shape (a
  second call while an earlier chain is still running starts a fully separate frame sequence), but every chain's
  own final step always resets the icon to the same solid state, so the only observable effect of two overlapping
  chains is a bit of extra, harmless flicker - which is what the decorative "glitch" effect is going for anyway.
  Left alone: there's no deterministic wrongness to assert (the jitter is `Math.random()`-driven), and
  de-duplicating a purely decorative animation would be unrelated-cleanup beyond this bug's scope.
- The memory-formatting difference between `CrashReport.renderReport()` (plain MB) and
  `CrashRecoveryActivity.memoryText()` (switches to GB above 1024MB) was checked and is an intentional design
  choice (exact value in the shareable report vs. a more readable on-screen summary), not a drift bug.
- No device verification - found and fixed by reading the deferred-callback pattern against its own reachable
  call sequence, not from a reported symptom.
