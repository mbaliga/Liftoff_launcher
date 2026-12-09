# semanticSearch (wave 86): Radar can offer "other apps like this one" for a known query

Source: owner - "I want an option to turn on semantic search in radar - so if I search for something like ola,
uber and rapido and other ride hailing services also show up, or if I search for swiggy, other food ordering
services to show up as well."

## Decision

A new, off-by-default `LauncherPrefs.semanticSearch` toggle ("Semantic search", Radar > Sources, right after
"Deep results"). When on, typing a known app's name also offers the other installed apps of the same kind.

The matching itself is a small, static, hand-maintained table (`SemanticCategories.kt`, in `feature-search`):
a handful of categories, each a set of well-known package names and a set of alias words that should trigger
it. Two categories ship: ride-hailing (Uber, Ola, Rapido, Lyft, inDrive, Bolt, Namma Yatri) and food delivery
(Swiggy, Zomato, Uber Eats, DoorDash, Blinkit). There is no live classification, no network call and no
on-device ML - a package name that turns out wrong is harmless (it just never matches anything installed); a
missing one just means that app isn't offered yet. The owner grows the table by editing the file.

`search-engine` is pure Kotlin with no Android dependency, so it cannot read the preference itself. The toggle
flows in the same way the existing `AppSearch.usage`/`categoryNameOf`/`appContext` singletons do: a `@Volatile
var AppSearch.semanticSearchOn`, set from a `SideEffect` in `SearchOverlay.kt` alongside the existing
`appContext` wiring. `AppSearch.rank()` only takes the semantic branch when a plain-query, non-operator Radar
search already ran (the same gate fuzzy matching uses) - so it stays out of the keyboard-picker/always-on-
keyboard mode that has no `appContext`, consistent with the rest of that function.

The new field was wired through all seven stops a Settings toggle needs: `HomeModel.kt` (the field),
`LauncherStores.kt` (persist read/write), `ProfileSettings.kt` (carried per profile), `SettingsReset.kt` (the
Radar reset group), `SettingsCategories.kt` (the row), `SettingsTabLayout.kt` (placed in Radar's Sources
section) and `SettingsRowMeta.kt` (Settings' own search keywords). `StudioSchemaW56Test.kt` was updated and
`web/liftoff-studio/schema.json`/`schema.js` regenerated so Liftoff Studio also knows this field exists.

## Verification

New `SemanticSearchW86Test` (`feature-grid`): `SemanticCategories.categoryFor` resolves "uber"/"ola"/"rapido"
to ride-hailing and "swiggy" to food delivery (and an unrelated word to nothing); with the toggle off, searching
"uber" finds only Uber; with it on, "uber" also surfaces Ola (but not Swiggy), "swiggy" also surfaces Zomato
(but not Uber), and an unrelated query like "notes" is unaffected either way.
`:feature-grid:testDebugUnitTest --tests SemanticSearchW86Test` -> **BUILD SUCCESSFUL**.
`:core-data:testDebugUnitTest --tests StudioSchemaW56Test` -> **BUILD SUCCESSFUL** (after regen).
`:core-design:testDebugUnitTest --tests TranslationCoverageTest` -> **BUILD SUCCESSFUL**.
`:core-data:compileDebugKotlin :feature-search:compileDebugKotlin :feature-grid:compileDebugKotlin
:app:compileDebugKotlin` -> **BUILD SUCCESSFUL**.

## Not done

- Only two categories ship (ride-hailing, food delivery) - the owner named these two explicitly; more can be
  added to `SemanticCategories.kt` the same way without touching any other file.
- Matching is exact-alias only (the query must equal an alias word, e.g. "uber", not "uber eats near me") - no
  fuzzy or partial matching was added on top of the existing fuzzy/query-language passes.
