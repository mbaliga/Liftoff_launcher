# rightSideKinds (wave 86): the right edge can hold a widget or the app drawer, not just Recents

Source: owner request, verbatim: "I want the right space to be configurable as well- I can have a widget or widgets here,
recent apps, app drawer, etc."

## What was there

`RightSide` (`core-data/RightSide.kt`) is architecturally an edge-reveal overlay panel - triggered by `rightOpen`/
`launchpadEdgeDrag`/predictive-back, the mirror image of `LeftPage` - not a page in the generic `pages` pager. Before this
wave it had three values: `RecentsPanel` (the only one that actually opened the edge-reveal card), `DockRail` (reveals the
dock instead), and `Off`. There was no way to put a widget or the app drawer there. The two building blocks this needed both
already existed but were unused for this: `LeftPage.Widget` (the proven left-side widget-hosting pattern, with
`leftWidgetId`, `pickingLeft`, the shared `widgetPicker`) and `DrawerTabs.kt` (`DrawerFilterState`/`rememberDrawerFilter()`/
`rememberFilteredApps()`/`DrawerFilterBar()`, a fully built app-drawer filter/tab/tag system with zero production callers
anywhere in the app before this wave).

## Decision: extend `RightSide` with `Widget`/`Drawer`, reusing the left-side widget pattern and finally wiring up `DrawerTabs`

Rather than invent a parallel "right panel content" architecture, two new enum values on the existing, already-wired
`RightSide`:

```kotlin
enum class RightSide(val label: String) {
    RecentsPanel("Recents panel"), DockRail("Dock rail"), Widget("A widget"), Drawer("App drawer"), Off("Off")
}
object RightSideDestinations {
    fun opensRecentsPanel(side: RightSide): Boolean = side == RecentsPanel || side == Widget || side == Drawer
    fun edgeRevealsDock(side: RightSide): Boolean = side == DockRail
}
```

`Widget` and `Drawer` share the exact same edge-reveal card as `RecentsPanel` (same `rightOpen`/predictive-back/edge-drag
mechanics, same sliver inset and fade) - `opensRecentsPanel` now covers all three, so the one `recentsEnabled` boolean in
`HomeScreen.kt` opens the card for any of them without touching its other four call sites; only what's drawn inside changes,
by a `when (prefs.rightSide)` added to the render block.

- **Widget**: a new `rightWidgetId: Int = -1` field on `LauncherPrefs`, device-bound exactly like `leftWidgetId`
  (`StateSchema.DEVICE_BOUND_PREF_KEYS`, `DeviceBound.rightWidgetOf`/`writeRightWidget`, cleared on a platform-restore by
  `PlatformRestoreGuard` and reset to the default on import by `StateCodec`, and exported as a `PendingWidget("rightSide", ...)`
  note the same way `leftPage` already is). Picking `RightSide.Widget` in Settings launches the existing shared widget
  picker (`pickingRight`, mirroring `pickingLeft`); the chosen widget renders full-screen via the new `RightWidgetPanel`
  (`app/.../RightSidePanels.kt`), a thin wrapper around the existing `HostedWidget`.
- **Drawer**: the new `DrawerPanel` (same file) wires `DrawerTabs.kt`'s filter infrastructure into a real screen for the
  first time - title, `DrawerFilterBar`, then a `LazyVerticalGrid` of `AppIcon`s using the existing filter/tag state - tap to
  launch, long-press to open the app menu, same as every other app-icon surface in the app.

Settings (`SettingsCategories.kt`): the "Right side" row picks a widget via `m.pickRightWidget` the same way "Left page"
already does for `pickLeftWidget` (choosing Widget with no widget picked yet opens the picker instead of just selecting the
option); a conditional "Choose widget" row appears underneath once one is picked or being picked, mirroring the left panel's
own "Choose widget" row exactly. `SettingsTabLayout.kt`'s "Right edge" section gained that row's literal so Studio's layout
scan and the row-count tests recognise it.

## Verification

Compiles clean (`:core-data:compileDebugKotlin :feature-grid:compileDebugKotlin :app:compileDebugKotlin`). Ran
`core-data`, `core-design`, and the relevant `app` tests (`SettingsTabsW57ModelTest`, `StateCodecTest`,
`StudioSchemaW56Test`) after the change; fixed the ones the new field/row touched:

- `StateCodecTest.CFG_01_everySettingIsCarried` - added `rightWidgetId` to its device-bound exclusion set (it's device-bound
  by design, same as `leftWidgetId`).
- `StudioSchemaW56Test` - added a `Fd("rightWidgetId", ...)` entry (device-bound, advanced, "recents" scene), an `APP_ROWS`
  mapping to "Home/Choose widget", `StateSchema.DEVICE_BOUND_PREF_KEYS` gained `"rightWidgetId"`, and regenerated
  `web/liftoff-studio/schema.json`/`schema.js` via `STUDIO_REGEN=1`.
- `SettingsReset` - added `rightWidgetId` to `EXCLUDED` (device-bound, never reset), matching `leftWidgetId`.
- `SettingsTabsW57ModelTest` - the `full` fixture now also sets `rightSide = RightSide.Widget, rightWidgetId = 5` so the
  conditional "Choose widget" row is exercised by `CFG_40_everyRowOfThePlacementTableIsNamedOnceAndExists` (it was dead
  without a state that triggers it); bumped `CFG_40_theRowCountsPerTab`'s `"Side panel" to 20` → `21` for the new row; the two
  positional `SettingsModel(...)` test call sites got the two new constructor parameters (`pickRightWidget`,
  `rightWidgetLabel`) inserted in their real position.

Not re-run in this pass: `SettingsArtW54Test` (new `RightSide.Widget`/`.Drawer` glyphs added to `SettingsArtHome.kt`'s
`rightSideArt`, not yet confirmed distinct by that test), and the broader `feature-grid`/`app` full-suite runs.

## Not done

- **No dedicated new test exercises the new UI paths directly** - picking `RightSide.Widget` opening the widget picker and
  then rendering `RightWidgetPanel`, or picking `RightSide.Drawer` rendering `DrawerPanel` with working filter/launch/
  long-press - beyond what the schema/reset/row-count tests above incidentally cover.
- **"Widget or widgets"**: only a single widget, same as the left side (`leftWidgetId`/`rightWidgetId` are each one id, not a
  list). Multiple stacked widgets on one side was not built.
- No device verification; this is JVM/Robolectric-test-level only.
