# comicAlert (wave 85): spidey-sense comic lines on low battery or signal

Source: owner request, verbatim: "I want the spidey-sense style comic lines as an option to show when network or battery
fall below a certain level." Scoping answer (asked before building): "Separate, distinguishable triggers" - low battery and
low signal must look or feel different from each other, never collapsed into one generic "something is low" effect.

## What was there

The comic-lines geometry itself (`ComicLines.kt`, a pure deterministic line generator) and a drawing helper (`ComicPainter` in
`SignalBackground.kt`) already existed, but as **permanently dead code**: `BackgroundPainter.draw()` hardcodes
`val wantComic = false // W35: the comic lines are the Alert effect now (IndicatorLayer, user-selected); the wallpaper no
longer draws them itself`. Wave 55's `calmStyle` consolidation retired the old `indAlert` concept entirely and replaced it
with the single-metric "calm indicator" system (`IndicatorLayer.kt`): one `metric: IndicatorMetric` (Signal *or* Battery,
`prefs.indicatorMetric`) and one `reading`, feeding ambient ring/pulse/glow effects - not comic lines, and structurally unable
to represent "both battery and signal low at once, each looking different" (it is one metric, one reading, one style).
Reviving comic lines therefore needed new wiring end to end, not a flag flip.

## Decision: an independent `ComicAlertLayer`, driven by its own dual-cause observer

Rather than extend `IndicatorLayer` (single-metric by construction), a new, parallel, opt-in layer:

```kotlin
// core-signals/ComicAlertLogic.kt
enum class ComicCause { None, Battery, Signal, Both }
object ComicAlertLogic {
    const val LOW_BATTERY_PERCENT = 15   // and not charging - a charging phone is not "running low"
    const val LOW_SIGNAL_LEVEL = 1       // 0 = none, 1 = weak
    fun causeOf(battery: BatteryState?, signal: SignalState?): ComicCause
}
```

- `core-signals/BatterySource.kt` (new): `BatterySource` interface + `FixedBatterySource` (tests) + `AndroidBatterySource`
  (a `callbackFlow` on the sticky `ACTION_BATTERY_CHANGED` broadcast, `Context.RECEIVER_NOT_EXPORTED`, no permission needed) -
  mirrors the existing `SignalSource`/`AndroidSignalSource` shape exactly, so battery and signal can be watched independently
  and concurrently (the single-metric `IndicatorSource` in `core-data` could not do both at once).
- `feature-grid/ComicAlertLayer.kt` (new): `rememberComicCause()` collects both sources (or injected `Fixed*` ones via
  `LocalBatterySource`/`LocalSignalSource`, mirroring the existing test-injection pattern) only while the layer is wanted and
  the host is `STARTED`; `ComicAlertLayer(on, dark)` composable draws nothing while `cause == None`, and otherwise paints one
  or two `ComicPainter` passes with a distinct ink per cause - the existing ink tone for Signal, a warm amber-red for Battery,
  both layered for `Both` - plus a polite live-region announcement ("Battery is low" / "Signal is low" / "Battery and signal
  are both low") for anyone not looking at the screen. `ComicPainter.draw(...)` gained an optional `tintRgb` parameter (default
  `null`, so the one existing call site that still exists only in dead code is unaffected) and a `seed` constructor parameter,
  so each cause's lines can be given a different look without duplicating the geometry class.
- `LauncherPrefs.comicAlertOn: Boolean = false` (new field, off by default) threaded through `LauncherStores` persistence, a
  new "Comic lines on low battery or signal" toggle in Settings &gt; Look &gt; Calm styles, the Studio export schema
  (`StudioSchemaW56Test.kt`'s `rawFields()`/`APP_ROWS`, regenerated into `web/liftoff-studio/schema.json`/`schema.js` via
  `STUDIO_REGEN=1`), `SettingsReset`'s "Look" page reset set, and `L10nW85comicAlert.kt`'s 8-language translations for the row
  label, its hint, and the three live-region strings.
- `HomeScreen.kt`'s `BackdropIndicator()` now calls `ComicAlertLayer(on = prefs.comicAlertOn, dark = isDarkSurface())` right
  beside the existing `IndicatorLayer(...)` call - same fixed-backdrop surface, independent of the calm-style/metric choice.

## Verification

New tests: `ComicAlertLogicW85Test` (core-signals, 7 tests - battery alone, signal alone, both-at-once is its own cause not
either one, neither is none, exact threshold boundaries, a charging phone never trips the battery cause even at 1%, an
unknown/negative battery percent never fires) and `ComicAlertWiringW85Test` (feature-grid, 5 tests - injected fixed sources
drive the layer to announce the right cause for battery alone, signal alone, and both; drawing nothing when neither is low;
drawing nothing at all when the toggle is off even if both are low).

Fixed one existing test the new Settings row changed: `SettingsTabsW57ModelTest.CFG_40_theRowCountsPerTab` (the "Calm styles"
section's new row actually lands in the `Look` tab, not `Radar` as topic name `T_INDICATOR` might suggest - `Look=24→25`,
`Radar` unchanged at `16`; verified against the test's own failure message before correcting the expectation, not guessed).

Revert-and-confirm (this session): changed `rememberComicCause()` to pass `null` for the live signal reading (so the cause
could never become `Signal` or `Both` from a real signal reading) → `ComicAlertWiringW85Test`'s
`W85_lowSignalAloneAnnouncesTheSignalCause` and `W85_bothLowAnnouncesItsOwnDistinctCause` failed, exactly as expected; restored
→ both passed again.

Ran `core-signals`, `core-design`, `core-data`, `feature-grid` and `app` module unit tests. One failure,
`WheelDebtW33Test.NFR_13_w33_section_nodes_do_not_overlap_and_keep_48dp_depth`, reproduces identically on a clean stash of this
session's changes (confirmed by stash round-trip just now) - pre-existing and unrelated to this feature, consistent with its
wave-83 history. The `app` module's full-suite run separately showed `AppSmokeTest`, `FilesCollectionsW53UiTest`, and
`SettingsPolishW58PanesTest`'s 3 tests failing only under full-suite load and passing individually - the documented, unresolved
`testFlake.md` (wave 60) Robolectric/Espresso flake, not a regression.

## Not done

- **No device verification.** Everything above is a JVM/Robolectric unit test. Nobody has seen the comic lines actually drawn
  on a real screen, confirmed the battery-cause tint reads as visually distinct from the signal-cause tint to a real eye, or
  exercised the live `AndroidBatterySource`/`AndroidSignalSource` broadcast-receiver path outside of the injected `Fixed*`
  sources the tests use.
- **No Robolectric broadcast-receiver test for `AndroidBatterySource` itself.** `ComicAlertWiringW85Test` exercises the
  composable wiring via `FixedBatterySource`/`FixedSignalSource`; `AndroidBatterySource`'s own `registerReceiver`/
  `ACTION_BATTERY_CHANGED` handling is untested, matching `IndicatorSource`'s existing battery receiver (also untested at that
  level in this codebase before this change).
- **Not tunable.** The 15%-battery and weak-signal thresholds (`ComicAlertLogic.LOW_BATTERY_PERCENT`,
  `LOW_SIGNAL_LEVEL`) and the two causes' colours are fixed constants; the owner asked for an on/off option ("as an option to
  show"), not a configurable threshold or colour picker, so none was built.
- **The system-wide overlay-over-any-app part of the original request is a separate, not-yet-started piece of work** - this
  layer only draws over Liftoff's own home screen, same surface as the existing calm indicators; drawing over other apps needs
  `SYSTEM_ALERT_WINDOW` and a foreground service, which this doc does not cover.
