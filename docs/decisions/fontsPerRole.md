# fontsPerRole (wave 85): one UI font choice could not be "titles in Space Grotesk, everything else different"

Source: owner request, verbatim: "I need the ability to select fonts for different parts of the launcher." Scoping answers
(asked before building, given the size of the change): every one of Settings/body text, Titles/section headers, App labels, and
Clock/hero text should get its own, independent font choice.

## What was there

`core-design/Type.kt`'s `HyleFont` was a single global font id (`LauncherPrefs.uiFont`, wave 52). `hyleTypography(family)` carried
that one family into all four `Typography` roles it defines (`displayLarge`, `headlineMedium`, `bodyLarge`, `labelSmall`); every
unstyled `Text()` in the app inherits `bodyLarge`'s family through Material3's ambient `ProvideTextStyle`. The one deliberate
exception was `rememberTitleFontFamily()`, hardcoded to Space Grotesk regardless of `uiFont` (wave 52's own "titles stay in Space
Grotesk"). App labels (`GridHome.AppLabel`) and the Glance hero clock (`ClockBlock.kt`'s `BigDigital`/`BigDigitalLine`/`Word`
styles) were bare, unstyled `Text()`s - riding the same ambient `bodyLarge` font as every settings row and dialog, with no way to
set them independently.

## Decision: three new independent font picks beside the existing one

`uiFont` keeps its old meaning - "Settings / body text", the ambient default every unstyled `Text()` still inherits. Three new
`LauncherPrefs` fields, each its own live singleton in `core-design` mirroring `HyleFont`'s shape, each defaulting to Space
Grotesk (exactly what titles and, ambiently, the clock/app labels already were):

```kotlin
// LauncherPrefs
val fontTitles: String = UiFonts.DEFAULT
val fontClock: String = UiFonts.DEFAULT
val fontAppLabels: String = UiFonts.DEFAULT

// core-design/Type.kt
object TitleFont { var id: String ... }       // rememberTitleFontFamily() now reads this instead of a hardcoded id
object ClockFont { var id: String ... }       // new: rememberClockFontFamily()
object AppLabelFont { var id: String ... }    // new: rememberAppLabelFontFamily()
```

Wired explicitly (no more riding the ambient default) into:
- `GridHome.AppLabel` and `GridHome`'s page-tile digital clock text.
- `ClockBlock.kt`'s Glance hero clock - `BigDigital`, `BigDigitalLine`, `Word` styles and their `measurer.measure` sizing calls
  (so text fit/wrap is computed against the real chosen family, not always Space Grotesk), plus the date line under it.
- The 4 activities that apply `HyleFont.apply(p.uiFont)` on launch/resume (`MainActivity`, `DesktopActivity`, `HomeScreen`,
  `ThemeImportActivity`) now also apply the 3 new singletons from their prefs fields.
- Settings (`SettingsCategories.kt`, Theme category): 3 new rows ("Font — titles", "Font — clock", "Font — app labels") beside
  the existing "Font" row, same `FontChoice` card picker. The existing row's hint changed from "Titles stay in Space Grotesk"
  (no longer true) to "The rest have their own fonts" (kept to 6 words for `SettingsHelpDiet`'s guard).
- `SettingsTabLayout.kt`'s placement table and `SettingsReset`'s "Look" page reset set, so the 3 new rows have a tab/section and
  reset with the rest of the Theme page.
- The Studio export schema (`StudioSchemaW56Test.kt`'s `rawFields()`/`APP_ROWS`, regenerated into `web/liftoff-studio/schema.json`
  and `schema.js` with `STUDIO_REGEN=1`) - the new prefs flow through `LauncherStores.writeAll`, the same function the settings
  export/import and `SettingsCodec` use, so they had to be in the schema or the completeness test (every exported key is in the
  schema) would fail.
- `L10nW85fontsPerRole.kt`: the 3 new row labels and the updated hint, in all 8 languages.

`OneUiTitleText` (`feature-grid/OneUiTitle.kt`) needed no change at all: it already called `rememberTitleFontFamily()`, which now
reads live state instead of a hardcoded id.

## Verification

New tests: `PerRoleFontW85Test` (core-design: the 3 singletons are live state, independent of each other and of `HyleFont`,
unknown ids fall back to the default) and `PerRoleFontW85Test` (core-data: the 3 fields default to Space Grotesk independent of
`uiFont`, survive `SettingsCodec` export/import, are read back from `SharedPreferences` independently, and are known to
`PrefsReset`) and `PerRoleFontWiringW85Test` (feature-grid: `AppLabel` actually renders in `AppLabelFont`'s family, not the UI
font, and a fresh install's app labels are still Space Grotesk). Fixed 3 existing tests the new Settings rows broke:
`SettingsTabsW57ModelTest` (Look tab row count 21 → 24), `SettingsVisualW54Test` (its "Font card shows a sample + the name"
special case needed the 3 new titles added), and `StudioSchemaW56Test` (new `Fd`/`APP_ROWS` entries, schema regenerated).

Revert-and-confirm (this session, on the core wiring): removed `rememberAppLabelFontFamily()` from `GridHome.AppLabel` →
`PerRoleFontWiringW85Test` failed on the exact assertion ("the app label uses its own font, not the UI font"); restored → passed
again.

Ran `core-design`, `core-data`, `feature-grid` and `app` module unit tests (several hundred to ~1800 each). Two failures are
confirmed pre-existing and unrelated (`WheelDebtW33Test`, a `feature-grid` geometry test; confirmed unrelated in wave 83 via a
stash round-trip). A handful of others (`FilesCollectionsW53UiTest`, `SettingsPolishW58PanesTest`'s 3 tests, 3 `Dock*` tests) only
fail when the full `app` suite runs together and pass individually on an unmodified checkout - this matches `testFlake.md`
(wave 60)'s own documented, still-unresolved Robolectric/Espresso flake under full-suite load, not a regression from this change.

## Not done

- **No device verification.** Every check here is a JVM/Robolectric unit test; nobody has seen the 4 new font rows, or text
  rendered in each of the 4 roles, on a real screen.
- **Theme packs, Looks, profile export, and the "current look" matcher do not carry the 3 new fields.** `uiFont` (now narrowly
  "Settings / body text") is still the only font a `.liftofftheme` file, a built-in Look, a profile's "Look" group, or
  `LookPresets.matches`/`current` can set or compare - picking a Look, importing a theme, or switching into a profile with a
  saved Look does not touch Titles/Clock/App labels, and a custom Look combining all 4 is never "the current Look" even if it
  matches on every field a Look can carry. Deliberately out of scope here: wiring every one of those four surfaces (parse,
  encode, snapshot/restore, diff/changes, matcher, 6 built-in Looks, `ProfileGroup.Look.keys` + the Studio schema's `ProfileSettings`
  completeness check) for 3 more fields is a second change on its own, not asked for by "select fonts for different parts" and
  not attempted under this wave's scope.
- The Comms panel, dialogs, and every other "Settings / body text" surface were left on the ambient `uiFont` default by design -
  the owner's 4 named buckets (settings/body, titles, clock, app labels) are exactly what got independent controls; nothing
  outside them was split further.
- The comic-lines-on-low-battery/signal and the system-wide overlay-over-any-app parts of the original request are separate,
  not-yet-started pieces of work - this doc covers only the font half.
