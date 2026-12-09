# paletteKeystrokeSum (wave 77): the keystroke macrobenchmark summed eight keystrokes into one "per-keystroke" sample

Source: a first manual review of `benchmark` (never had one - zero mentions in `docs/decisions/` before this).
The module is opt-in and has never been compiled here (`benchmark/README.md`), so this was found and fixed by
reading the measured block against the metric's documented aggregation, not from a device run.

## What was wrong

`PaletteBenchmarks.kt`'s own doc comment for `NFR_04_paletteKeystroke` claims the test measures "each keystroke
to updated app results, 50 ms p95" - matching the budget it is checked against, `Budgets.PALETTE_KEYSTROKE`
(`core-quality/src/main/kotlin/com/bos/sphere/core/quality/Budgets.kt:10`, 50 ms).

The measured block instead was (`PaletteBenchmarks.kt:41-44`, before this fix):

```kotlin
) {
    pressHome(); startActivityAndWait()
    device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 15)
    "calendar".forEach { device.executeShellCommand("input text $it") }
    device.waitForIdle()
}
```

`"calendar".forEach { ... }` sends eight separate `input text` keystrokes inside the single measured block, each
one changing the palette's `query` state. `PaletteTraceEffects` (`feature-grid/src/main/kotlin/com/bos/sphere/
feature/grid/PaletteTrace.kt:30-35`) opens a fresh `Liftoff.paletteKeystroke` async trace section on every
`LaunchedEffect(query)` keyed on the new query value, i.e. once per keystroke - so one iteration of this test
emits eight separate `Liftoff.paletteKeystroke` spans, not one.

`TraceSectionMetric`'s default `Mode` is `Sum`: it reports the total duration of every matching trace section
found inside the measured block as a single per-iteration sample. So each of the 20 iterations produced the sum
of all eight keystrokes' latencies, not a single keystroke's latency - roughly an 8x-inflated number compared
against a budget that is, by the test's own naming and the spec (`docs/SPEC_STATUS.md` NFR-04: "the span covers
app results only", single-keystroke JVM equivalent in `PaletteBudgetTest`), meant to be a *single* keystroke's
cost. A benchmark wired this way can never give a usable pass/fail signal against the 50 ms budget: a real
per-keystroke regression of a few ms is swamped by the fixed ~8x multiplier baked into every run, and a genuinely
fast single keystroke could still report as a budget failure purely from being summed eight times over.

## Decision: isolate exactly one keystroke inside the measured block

Move the palette-open swipe and all but the last character of the typed word into `setupBlock` (outside
measurement); the measured block now sends only the final keystroke:

```kotlin
@Test fun NFR_04_paletteKeystroke() = rule.measureRepeated(
    packageName = pkg, metrics = listOf(TraceSectionMetric("Liftoff.paletteKeystroke")), iterations = 20,
    startupMode = StartupMode.WARM, compilationMode = CompilationMode.Partial(),
    setupBlock = {
        pressHome(); startActivityAndWait()
        device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 15)
        "calenda".forEach { device.executeShellCommand("input text $it") }
        device.waitForIdle()
    },
) {
    device.executeShellCommand("input text r") // the single measured keystroke
    device.waitForIdle()
}
```

`setupBlock` runs before metric collection starts for that iteration (same `MacrobenchmarkScope`, same public
`measureRepeated` parameter already used elsewhere for state that must happen but not be measured), so the seven
setup keystrokes' trace sections never enter the measured window. The measured block then contains exactly one
query change, so exactly one `Liftoff.paletteKeystroke` span, so `Mode.Sum` over one span is just that span's
own duration - the metric now equals what the test's name and the budget both already claimed it measures.

## Verification

This module has never been compiled or run on a device here (opt-in, `androidx.benchmark:benchmark-macro-junit4`
and `androidx.test.uiautomator` are not in the offline Gradle cache - the pre-existing condition `benchmark/
README.md` already documents), so no mechanical build or test run was possible, matching the prior decision
records for this kind of module. Verified instead by hand-tracing the control flow:

- Confirmed `PaletteTraceEffects`'s second `LaunchedEffect(query)` (`PaletteTrace.kt:30`) opens and closes one
  `TraceSections.PALETTE_KEYSTROKE` async section per distinct `query` value it sees, by re-reading the effect
  key (`LaunchedEffect(query)`) and its `beginAsyncSection`/`endAsyncSection` pair.
- Confirmed the original block's `"calendar".forEach { device.executeShellCommand("input text $it") }` issues
  eight separate `adb shell input text` invocations, one per character, each able to change `query` and so each
  able to trigger its own `LaunchedEffect(query)` run (traced through `SearchOverlay.kt:316`'s
  `PaletteTraceEffects(query)` call site, which receives the live, per-keystroke `query` value).
  `TraceSectionMetric`'s default `Mode.Sum` (androidx.benchmark.macro's documented default, used unqualified at
  both `TraceSectionMetric(...)` call sites in this file) therefore summed all eight.
  With the fix, the measured block issues exactly one `input text` call, so exactly one query change, so exactly
  one span - traced the same way with the edited file to confirm no stray keystroke remains inside the measured
  closure.
- Checked `NFR_03_paletteOpen` in the same file for the identical pattern: its measured block performs one swipe
  (one palette-open event) and no typing, so it only ever emits the `PALETTE_OPEN`/`PALETTE_FIRST_RESULTS` pair
  once per iteration (`PaletteTrace.kt:21-28`, keyed `LaunchedEffect(Unit)`) - that test was not affected and was
  left unchanged.
- Checked `HomeBenchmarks.kt`'s two `TraceSectionMetric("Liftoff.homeInteractive")` uses: `HomeTiming` emits that
  section once per activity launch, and each of those measured blocks performs exactly one `startActivityAndWait()`,
  so `Mode.Sum` there already equals a single occurrence - no similar bug.
- Revert-and-confirm (of the reasoning, since the code cannot be executed): re-read the pre-fix block and confirmed
  removing `setupBlock` and putting all eight characters back in the measured closure reproduces the eight-span
  sum described above; re-applied the fix and re-confirmed the measured closure contains only the one trailing
  `input text r` call.

## Not done

- No device verification - the module has never been compiled or run here at all (pre-existing: no network
  access to fetch `androidx.benchmark:benchmark-macro-junit4` / `androidx.test.uiautomator`), so the actual p95
  numbers before and after this fix are unknown; this record fixes the measurement's structure, not a reported
  number.
- Did not add a JVM-level regression test for this fix: a macrobenchmark's trace-section aggregation cannot be
  exercised by a fast unit test without the real `androidx.benchmark.macro` runtime and an instrumented device,
  and the module has no test source set of its own. `PaletteBudgetTest` (search-engine, JVM) already measures
  real per-keystroke latency with its own direct timing and is unaffected by this file.
- `BaselineProfileGenerator.kt` types the full `"cal"` word in one profile-collection pass; left unchanged - a
  baseline-profile collection run has no pass/fail budget and no `TraceSectionMetric`, so the same aggregation
  bug cannot occur there.
- `NFR_02_coldStart` and `NFR_01_warmHomePress` both call `pressHome()` inside their measured block, ahead of
  `startActivityAndWait()`. Read closely and left alone: `StartupTimingMetric` is computed from the launch
  intent's own system events (`timeToInitialDisplayMs` and friends), not from the measured block's wall-clock
  span, so the extra `pressHome()` call adds iteration time but does not change what either metric reports;
  fixing it would be speculative cleanup, not a demonstrated bug.
