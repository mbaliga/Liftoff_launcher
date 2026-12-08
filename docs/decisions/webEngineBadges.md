# webEngineBadges (wave 86, part 3): search-engine cards get a brand badge, not a shared magnifier

Source: owner screenshot of the Radar settings page's Web engine row, circled: "Replace these with actual
provider icons."

## What was wrong

Wave 54's own `webEngineArt` (`SettingsArtLook.kt`) was a deliberate, documented choice: every engine
(Google, DuckDuckGo, Bing, Brave, Ecosia, Startpage) drew the exact same neutral magnifier glyph, told apart only
by the name printed under the card - the doc comment said so outright ("no logo of any search engine is drawn"),
and `SettingsArtW54Test` explicitly carried `distinct = false` for this one row to allow it. The owner now wants
the opposite: each engine recognisable by its card alone.

## Decision

Each `WebEngine` value gets its own brand-tinted round badge with a small glyph that recalls (not reproduces)
the real company's mark - a simplified silhouette, not the company's own trademarked logo artwork, drawn the
same way every other illustration in this file is (code, no bitmaps, from `VisualArt`/`DrawScope`):

- **Google** - a four-colour ring in the brand's own red/yellow/green/blue, standing in for the wordmark.
- **DuckDuckGo** - an orange-red badge with a simplified white duck head + bill silhouette.
- **Bing** - a teal badge with a ribbon-swoosh shape in place of the butterfly wordmark.
- **Brave** - an orange-red badge with a plain shield outline (no inner lion detail).
- **Ecosia** - a green badge with a simple leaf-and-stem glyph.
- **Startpage** - a purple badge with an eye glyph (an almond outline and a pupil).

Unlike every other illustration in this file, `webEngineArt` ignores the ink it is given - a brand badge keeps
its own colour in both the dark and the light theme, the same way a real favicon would.

## Verification

`SettingsArtW54Test`'s `distinct = false` override for "Web engine" is removed (now uses the default, `true`,
like every other row) - the existing CFG-23 exhaustiveness/distinctness check now also proves these six badges
are visually distinct from each other, in both inks, same as the rest of the suite.
`:feature-grid:testDebugUnitTest --tests SettingsArtW54Test` -> **BUILD SUCCESSFUL**.
`:feature-grid:compileDebugKotlin` -> **BUILD SUCCESSFUL** (switched `quadraticBezierTo` to the newer
`quadraticTo` while writing this to avoid introducing fresh deprecation warnings).

## Not done

- These are simplified, from-scratch glyphs meant to evoke each brand at a small size, not pixel-accurate
  reproductions of the companies' own registered logos - if this ships and any of the six is felt to misrepresent
  its brand, revisit the specific glyph, not the overall approach.
- No bitmap/real-render assets were added (consistent with `settingsCardsPolish.md`'s "not done" note) - these
  are still code-drawn, like everything else `OneUiVisualCard` shows.
