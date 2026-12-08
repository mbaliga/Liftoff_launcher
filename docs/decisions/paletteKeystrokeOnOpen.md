# paletteKeystrokeOnOpen (wave 84): opening the palette with a pre-typed query logged a fake keystroke

Source: the same adversarial `core-quality`/`core-signals` review pass as `sessionLedgerRace.md` (wave 84); this
finding's file, `PaletteTrace.kt`, is in `feature-grid` but was pulled in because `core-quality`'s own
`TraceSections.kt` (the `Liftoff.paletteKeystroke` constant NFR-04 measures) is its direct counterpart, and the
finder agent assigned to `TraceSections.kt` traced every call site of the trace section it defines.

## What was wrong

`PaletteTraceEffects`'s `LaunchedEffect(query)` only skipped the spurious "this is the open, not a keystroke" span
when the initial query happened to be empty:

```kotlin
if (query.isEmpty() && seq.intValue <= 1) return@LaunchedEffect
```

But PAL-01's type-to-search entry point (`HomeScreen.kt`: pressing a printable key on the home screen) opens the
palette with a **non-empty** initial query - the character the user just pressed. On that first composition,
`LaunchedEffect(query)` still fires with `query` non-empty, so the `isEmpty()` guard is false and the exemption never
applies: a bogus `Liftoff.paletteKeystroke` async trace span gets recorded for the palette *opening*, not for a real
keystroke, every time it's opened via the documented type-to-search flow - corrupting the NFR-04 metric
(`TraceSectionMetric`, `Mode.Sum`) on what is likely the most common way the palette is opened at all.

## Decision: an unconditional "skip exactly the first run" flag, not an emptiness check

```kotlin
val isInitialQuery = remember { mutableStateOf(true) }
LaunchedEffect(query) {
    if (isInitialQuery.value) { isInitialQuery.value = false; return@LaunchedEffect }
    // ...records the real keystroke span...
}
```

This skips the open-triggered first run of `LaunchedEffect(query)` regardless of whether the initial query is empty
or pre-typed, while every subsequent query change (a real keystroke) still records its span normally.

## Verification

New test file `PaletteTraceTest.kt` (`feature-grid/src/test/kotlin/com/bos/sphere/feature/grid/`), three
Robolectric/Compose tests using `ShadowTrace.getPreviousAsyncSections()` to observe actual
`Trace.beginAsyncSection`/`endAsyncSection` calls:
- opening with a pre-typed query ("a") must not emit a `paletteKeystroke` span;
- opening empty then editing still emits a span for the real edit;
- opening with a pre-typed query then editing further still emits a span for that real edit.

Revert-and-confirm, done twice (fixing agent, then an independent agent from scratch):
1. With the fix: all 3 tests pass.
2. Reverted only `PaletteTrace.kt` (test kept): 2 of 3 failed - exactly the two "no spurious span on open" cases
   (the pure-empty-query case still passed, as expected, since the old guard worked for that one case only).
3. Restored the fix: all 3 pass again.

## Not done

- No device verification: found by reading `PaletteTraceEffects` against `HomeScreen.kt`'s real call site for the
  type-to-search entry point, not from a reported symptom. All three tests run in Robolectric.
