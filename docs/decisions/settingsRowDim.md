# settingsRowDim (wave 66): finishing CFG-31's "dimmed with a reason" rollout

Source: `docs/SPEC_STATUS.md`'s CFG-31 row, left `partial` since wave 56 with three named gaps: the Look block ("Backdrop dimming",
"Also show regular battery"), the Gestures density row, and the dock panes' rows when the dock is forced.

## What was actually wrong

This was an **incomplete rollout of an existing pattern**, not a bug in the pattern itself. The mechanism (`ItemMeta.disabledReason`,
`disabledUnless`, `OneUiRowFrame`'s dimmed alpha + `stateDescription` + `testTag(OneUiTags.DISABLED_ROW)`, and `SettingsIndex` carrying
`disabledReason` into search hits) has been correct and fully tested since wave 56 (`feature-grid/.../SettingsMeta.kt:38-45`,
`SettingsOneUiParts.kt:192-202`). Reading the three gaps in the real source as of this wave found:

1. **Look block.** `SettingsCategories.kt:703-704` ("Backdrop dimming") and `:749-750` ("Also show regular battery and signal") already
   carry `.disabledUnless(...)`, added in wave 58 under a different id (CFG-66, commit `6830d929`, "Settings polish: help diet guard,
   last dimmed rows..."). Covered by `SettingsPolishW58AppTest.kt:111-112` and `:116-127`, and by `CalmStyleRowsW55Test.kt:56-67`.
2. **Gestures density row** ("Pinch changes grid density", `SettingsCategories.kt:632-638`) was fixed in the same wave 58 commit
   (`.disabledUnless(surface.hasDensity, ...)`), also covered by `SettingsPolishW58AppTest.kt:116-127` and exercised by
   `DefectsW58AppTest.kt:78-80`.
   Neither of the above needed a code change this wave - wave 58 closed them under CFG-66 without anyone going back to update CFG-31's
   "not done" note, which is why the status row still read `partial`.
3. **The dock panes' rows when the dock is forced** was the one real gap. The live dock sheet (`DockHost.kt:228`, built for the home
   surface) has carried a `forcedReason` (`DockOptionRules.forcedReason`, "Right side is Dock rail" / "The desktop always shows it")
   since wave 58 (CFG-66, `DockOptionsW58Test.kt`), dimming its own "Show the dock" switch correctly. But Ground Control's own Settings
   page for the dock (`DesktopSettingsPane.kt`'s `desktopCategory()` → `DockSettingsPane` → `DockSettingsContent`,
   `feature-dock/.../DockPages.kt:112-161`) always called `DockOptionsBody(manager, tier, DockOptionsScope(), ...)` with the bare default
   scope (`canHide = true`, `forcedReason = null`). So opening Settings > Desktop & dock > Dock with Right side set to Dock rail showed
   "Show the dock" as a plain, active switch the owner could toggle off - a toggle that would never take effect while that condition
   holds, and said nothing about why. That is exactly the "clickable but broken" case the pattern exists to avoid.

## Decision: thread the same `DockOptionsScope` into the Settings page that the live sheet already uses

No new mechanism. `DockSettingsContent` now takes an optional `scope: DockOptionsScope = DockOptionsScope()` and passes it straight to
`DockOptionsBody` instead of a hardcoded one (`feature-dock/src/main/kotlin/com/bos/sphere/feature/dock/DockPages.kt:112-127`).
`desktopCategory()` takes an optional `forcedReason: String?` (`app/src/main/kotlin/com/bos/sphere/ui/DesktopSettingsPane.kt:47-57`),
passed down through `DockSettingsPane(kind, forcedReason)` (`:144-145`) to `DockOptionsScope(canHide = forcedReason == null, forcedReason
= forcedReason)` at the `DockSettingsContent` call site (`:159-162`). `SettingsCategories.kt:842-845` computes that reason the one way
Settings itself can know the dock is forced - `p.rightSide == RightSide.DockRail` - through the exact same shared rule the live sheet
uses: `DockOptionRules.forcedReason(forceEnabled = false, alwaysShown = ...)`. A connected desktop's `forceEnabled` has no meaning on this
page (it is not rendered on the desktop surface) and is correctly left `false`, always.

Every other default parameter kept the previous behavior exactly (`desktopCategory()` with no argument, used by four existing tests,
still returns what it always returned), so this is additive, not a behavior change to anything already passing.

## Verification

- `app/src/test/kotlin/com/bos/sphere/ui/DockForcedCfg31Test.kt` (new, 5 tests): `CFG_31_theDockPageDimsShowTheDockWithWhyWhenRightSideForcesIt`
  and `CFG_31_theDockPageLeavesShowTheDockActiveWhenNothingForcesIt` render `desktopCategory(forcedReason).items["Dock"].content` directly
  and check the `dock.show` node's `SemanticsProperties.Disabled` + `StateDescription`, that it stays visible and tappable (a tap does
  nothing while forced, reacts normally while not), and `CFG_31_theRealSettingsPipelineForcesTheRowFromRightSideAloneWithNoOtherChange`
  / `...LeavesTheRowActiveWithTheDefaultRightSide` do the same through the real `buildSettingsCategories` pipeline, not by calling
  `desktopCategory` by hand - proving `SettingsCategories.kt` itself reads `LauncherPrefs.rightSide`.
- Confirmed the tests fail without the fix: reverting the three production files (`DesktopSettingsPane.kt`, `SettingsCategories.kt`,
  `DockPages.kt`) while keeping the new test file makes `:app:compileDebugUnitTestKotlin` fail outright (`desktopCategory()` no longer
  takes an argument) - the strongest form of "fails without the fix", since the API the test needs does not exist yet. Restoring the
  three files makes all 5 new tests, plus the full existing `SettingsCoreW56*`, `SettingsPolishW58*`, `SettingsPolishW63Panes*`,
  `DockDeskReview*`, `SettingsHomeW52*`, `DockDialogsW24*` and `DockOptionalW24*` suites, pass.
- `:feature-dock:testDebugUnitTest` (374 tests): one failure, `DockSheetW55Test.DCK_01_edit_02_tapTheXToRemoveAnIconAndTheHomeBehindIsNotTouchable`
  ("could not find any node ... ContentDescription = 'Bravo'"), reproduced identically with this wave's three production files stashed
  out - a pre-existing flake unrelated to this change (also the one `dockScrollStuck.md`, wave 65, already names as a known flake).

## Not done

- No device or real-TalkBack-screen-reader verification of any of the three rows - everything above is Robolectric/Compose-test
  semantics (`stateDescription`, `Disabled`), the same limitation every other CFG-31/CFG-66 record in this area already carries.
- The Look block and Gestures density row needed no code change (gap 1 and 2 above were already fixed in wave 58); this wave only
  updated `SPEC_STATUS.md` to say so and did not re-verify wave 58's own fix beyond re-running its existing tests.
- A genuinely *connected desktop display* forcing the dock has no equivalent check on this Settings page (and correctly so: the page is
  not rendered on the desktop surface, so there is nothing to dim for that condition here) - only the Right-side-is-Dock-rail case was
  in scope and is covered.
