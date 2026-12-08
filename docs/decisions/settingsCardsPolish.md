# settingsCardsPolish (wave 86, part 2): finer line-art across the settings illustrations

Source: owner feedback alongside a reference (how clackpad, a sibling app, treats its own real-render option
cards): "the settings items need... the diagrams inside need finer lines... Actual renders are better to use."

## What changed

Part 1 of this wave (`docs/decisions/launchpadRailEdgeBulge3.md`'s sibling commit) reworked `OneUiVisualCard`
(`feature-grid/.../OneUiVisualChoice.kt`) itself: no more drawn outline on every card (identity now comes from
the card's own background tone plus a soft shadow, stronger when selected; a border only ever appears for
keyboard/controller focus), wider `VisualCards.Gap`/`RowGap` (10/6dp -> 14/10dp), and the shared drawing kit's
own default line widths thinned (`line`/`lineIn` 1.5f->1.1f, `arrow` 2f->1.5f, `phoneFrame` outline 1.5f->1.1f).

This part finishes the "finer lines" half across every illustration file that still had its own hand-written
stroke-width literals (not using the kit's defaults): `SettingsArtHome.kt`, `SettingsArtLook.kt`, `DockCards.kt`,
`SettingsArtApp.kt`, `HomeQuickSheetCards.kt` (`BackgroundPane.kt` had none to change). Every explicit
stroke/line-width literal was reduced by roughly 25-30% with a floor (0.8dp for hairlines, 1.0-1.1dp for
mid-weight lines, 1.6dp for the heaviest strokes) so no line thins to invisibility; radii, positions, colours,
alphas and digit-segment thicknesses were left untouched - this is a line-weight pass only, not a redraw.

## Not done / scoped out

- **"Actual renders are better to use."** clackpad's own option cards (`SettingsActivity.kt`'s
  `rowsRailsCards`/`snapTileRow`) use pre-rendered bitmap crops of the real keyboard (`tile_<family>_<value>`
  drawables, built by a separate render pipeline under `tools/`), not vector Canvas illustrations. Liftoff's
  `OneUiVisualCard` system is the opposite design on purpose (wave 54: "no bitmaps" - one small drawing kit so
  every illustration ships as code, scales to any density/theme without new assets, and is covered by
  `SettingsArtW54Test`'s exhaustiveness check). Switching any of it to real renders is a materially bigger
  change - it needs an actual render pipeline (something to produce the bitmaps, a naming/versioning scheme, a
  place to store them, and a decision about whether every future enum value still needs a code illustration or
  only a bitmap) - not a follow-on of a line-weight-and-spacing pass. This wave only thins and respaces the
  existing vector illustrations; moving to real renders is a separate, larger decision for the owner to make
  before it's scoped.

## Verification

`:feature-grid:testDebugUnitTest --tests SettingsArtW54Test` (the suite that renders every illustration value in
both inks and asserts each one draws something and stays distinct from its siblings) - **BUILD SUCCESSFUL**,
unchanged by the floors chosen. `:app:compileDebugKotlin`, `:feature-grid:compileDebugKotlin`,
`:feature-dock:compileDebugKotlin` all green. `:feature-dock:testDebugUnitTest` has one pre-existing flake
(`DockSheetW55Test.DCK_01_edit_06_anIconsLongPressMenuIsStillASmallContextMenu`, a Robolectric node-lookup race
unrelated to drawing) - confirmed pre-existing by stashing this wave's changes and reproducing the same failure
on the unchanged tree, then restoring the stash.
