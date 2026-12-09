# sessionLedgerRace (wave 84): a crash in the first seconds after launch could be hidden or misattributed

Source: an adversarial Find->Refute->Fix->Verify pass over `core-quality` and `core-signals` (neither had ever had a
dedicated review before - every other module in the repo had at least one by wave 83). 15 finder agents each read
one file against its real callers and `docs/Spec.md`; 5 candidate findings went through a 3-vote adversarial
refutation panel; 4 survived, were fixed, and were independently re-verified via a fresh revert-and-confirm cycle by
a separate agent from the one that fixed them.

## What was wrong

`LiftoffApplication.onCreate()` started the session-ledger write and installed the crash handler back to back, with
no ordering guarantee between them:

```kotlin
thread(name = "liftoff-session-ledger") { runCatching { ledger.sessionStarted() } }.start() // appends "S"
CrashFreeLedger.install(ledger) // installs a global uncaught-exception handler that appends "C" on any crash, for life
```

`sessionStarted()` ("S") ran on an unjoined background thread; `install()` ran immediately after on the calling
thread and, from that point on, any uncaught exception anywhere in the process synchronously appends "C" to the same
file. There was no synchronization ensuring "S" for the current launch was durably written before a crash could be
recorded against it.

Failure scenario: code running shortly after `install()` (e.g. early in `MainActivity.onCreate`) throws before the
background thread has run `sessionStarted()`. The crash handler appends "C" with no matching "S" for that launch. On
a first-ever launch this makes `sessions.txt = ["C"]`; `CrashFreeLedger.crashFreePercent()` sees `sessions == 0` and
reports **100% crash-free**, hiding the crash entirely. On the next successful launch, the stale thread finally
appends "S", making the file `["C", "S"]` - now `sessions == 1`, `crashed == 1`, and the pane reports **0% crash-free**,
misattributing the earlier crash to the later, healthy launch. Both directions corrupt the NFR-09 crash-free metric.

## Decision: join the session-ledger thread before installing the crash handler

```kotlin
companion object {
    fun wireCrashFreeLedger(dir: File) {
        val ledger = CrashFreeLedger(dir)
        thread(name = "liftoff-session-ledger") { runCatching { ledger.sessionStarted() } }.apply { start(); join() }
        CrashFreeLedger.install(ledger)
    }
}
```

The write still happens off the main thread (so `onCreate` itself isn't blocked on this being the very first thing
it does), but `onCreate` now waits for it to finish before the crash handler goes live - no launch is ever exposed to
the install-before-session-start window again.

## Verification

New test `ReliabilityTest.NFR_09_theSessionStartIsJoinedBeforeTheCrashHandlerIsInstalled`
(`core-quality/src/test/kotlin/com/bos/sphere/core/quality/ReliabilityTest.kt`), a source-ordering assertion (in the
style of this repo's existing wiring tests, e.g. `CrashRecoveryWiringTest`) that `join()` textually precedes
`CrashFreeLedger.install(` inside `wireCrashFreeLedger`. A timing-based functional test (simulating a crash
immediately after the extracted call) was tried first but did not reliably fail pre-fix in this sandbox - the
background thread's trivial file write consistently beat the simulated crash on wall-clock timing here, so the race
was not observable that way; the source-ordering assertion is what actually flips reliably.

Revert-and-confirm, done twice (once by the fixing agent, once independently by a different agent from scratch):
1. With the fix: `:core-quality:testDebugUnitTest --tests "com.bos.sphere.core.quality.ReliabilityTest"` -> **BUILD SUCCESSFUL**.
2. Reverted only the production change (`.apply { start(); join() }` back to plain `.start()`): -> **FAILED**,
   the new test's "the session-start thread is joined" assertion.
3. Restored the fix: -> **BUILD SUCCESSFUL** again.

## Not done

- No device verification: this is a process-startup race, found by reading `LiftoffApplication.onCreate` against
  `CrashFreeLedger`'s own counting logic, not from a reported crash. The regression test is a static source-ordering
  check, not a live race reproduction (see above for why).
