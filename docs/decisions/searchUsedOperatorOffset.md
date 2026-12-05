# searchUsedOperatorOffset (wave 76): `used:>7d` and friends silently matched nothing at all

Source: the same backlog-survey-driven review wave. `feature-search` had never had a manual code review pass
before this one; `search-engine` (vendored underneath it) was already reviewed in wave 66
(`docs/decisions/searchEngineReview.md`) and is not re-reviewed here.

## What was wrong

`AppSearchCore.kt`'s own class doc advertises `used:>7d` (also `opened:`, `last:`) as valid query syntax, right
next to the working `used:today` / `used:yesterday` forms. It never worked.

`QueryParser.parseFacetBody` (search-engine, `QueryParser.kt:388-395`) strips the comparison operator before the
facet ever sees the value: `used:>7d` arrives at `FacetField.matches` as `op = Op.GT`, `value = "7d"` - the
leading `-` is gone, consumed as part of stripping the `>`. But `RelativeDate.resolveRange` (search-engine,
`RelativeDate.kt:65`) only recognises the relative-offset shape with its dash still attached: `RELATIVE_OFFSET =
Regex("^-(\\d+)([dwm])$")`. `"7d"` (no leading `-`) matches none of `resolveRange`'s branches - not `today`, not
an ISO date, not a bare year, not a month name, and not `RELATIVE_OFFSET` - so it returns `null`.

`AppSearchCore.kt:76` (the `used` facet's own `match` lambda, feature-search's code, not search-engine's) turned
that `null` straight into `return@facet false` for every subject, for every call. So any query combining an
operator with a relative day/week/month offset - `used:>7d`, `used:<2w`, `used:>=30d`, `opened:<1m` - evaluated
to "false for everyone", silently, with no error and no diagnostic surfaced to the query box. `used:today`,
`used:yesterday`, an explicit ISO date and a `..` range all kept working, because none of those shapes needs the
dash (ranges are decomposed by the engine into `GTE low` / `LTE high` calls with the two dates handed over bare,
which do match `ISO_DATE` directly) - so the bug was invisible unless you tried exactly the operator-plus-relative-
offset form the module's own doc calls out as a worked example.

The existing test (`AppSearchCoreTest.used facet understands relative dates`) only asserted
`"pubg" !in keys("used:>3d")` - true, but *trivially* true, since the facet matched nobody at all; the test gave
no signal that the feature was dead.

## Decision: fall back to the dashed form when the bare one doesn't resolve

```kotlin
val range = RelativeDate.resolveRange(v, ctx, zone) ?: RelativeDate.resolveRange("-$v", ctx, zone) ?: return@facet false
```

Try `v` exactly as handed to us first (covers `today`, `yesterday`, an ISO date, a bare year, a month name, and
an already-dashed value); only if that fails, retry with a `-` prefixed, which is the one shape the parser's
operator-stripping can produce that `RelativeDate` doesn't recognise on its own. Nothing else about the facet's
behaviour changes.

## Verification

New test `AppSearchCoreTest.an operator'd relative offset still resolves apps used within that window`: with the
module's existing fixture apps (`mail` used 1 hour ago, `chess` 1 day ago, `fb` 2 days ago, `pubg` 9 days ago,
`fit` 20 days ago), `keys("used:>3d")` must equal exactly `{"mail", "chess", "fb"}`.

- Fix applied: `./gradlew :feature-search:testDebugUnitTest` - `BUILD SUCCESSFUL`, all 10 tests in
  `AppSearchCoreTest` pass (verified via the generated `TEST-...AppSearchCoreTest.xml`: `tests="10" failures="0"`).
- Fix reverted (test kept): `./gradlew :feature-search:testDebugUnitTest --tests
  "com.bos.sphere.feature.search.AppSearchCoreTest"` - `FAILED`: `an operator'd relative offset still resolves
  apps used within that window FAILED / java.lang.AssertionError at AppSearchCoreTest.kt:52` (the
  `assertEquals(setOf("mail", "chess", "fb"), recent)` line - `recent` was empty).
- Fix restored: `./gradlew :feature-search:testDebugUnitTest` - `BUILD SUCCESSFUL` again, full module suite
  green.

## Not done

- The `used` facet also treats `Op.GT` identically to `Op.GTE` (and `Op.LT` identically to `Op.LTE`): both compare
  against the same day-granularity `Range`, so `used:>3d` and `used:>=3d` include an app used exactly on the
  boundary day the same way. Read closely and left alone - `RelativeDate.Range` only resolves to whole calendar
  days/weeks/months, there is no finer instant to draw a strict-vs-inclusive line at within a single day, and
  nothing in this module's docs or tests claims the two operators should differ here. Fixing it would be a
  speculative semantic change, not a demonstrated bug.
- No device verification - found and fixed by reading the facet's value against what the parser actually hands
  it, not from a reported symptom. The rest of `feature-search` (`AppSearch.kt`'s ranking/caching, `SearchKeyboard.kt`,
  `SearchModel.kt`'s suggestions and section ordering, `AppRanking.kt`, `TypeToSearch.kt`, and the Android-framework
  palette wiring in `AndroidPalette.kt`/`PaletteHost.kt`/`FileIndexAndroid.kt`) was read in full against
  `docs/SPEC_STATUS.md`'s PAL rows and its call sites in `app/` and `feature-grid/`, and found consistent; the
  Android-framework-facing palette files have no Robolectric/Mockito dependency in this module, so they are read
  carefully but not independently unit-testable at this layer.
