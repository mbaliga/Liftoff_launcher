# webEngineIcons (wave 86, part 4): search-engine cards draw the real brand mark, not a badge that evokes it

Source: owner, after seeing `webEngineBadges.md`'s hand-drawn badges: "No id like them to be actual icons of
those providers."

## What was wrong

`webEngineBadges.md` (this same wave, part 3) deliberately avoided each company's actual logo artwork and drew
a simplified, from-scratch glyph instead - a four-colour ring standing in for Google, a plain shield for Brave,
and so on. The owner wants the real mark, not an evocation of it.

## Decision

`webEngineArt` now draws genuine vector logo data for five of the six engines, sourced from
[Simple Icons](https://simpleicons.org) (CC0-licensed, so redistributing the path data carries no trademark
or licensing risk beyond the mark itself): Google, DuckDuckGo, Brave, Ecosia and Startpage each get their
official SVG path drawn at the official brand colour. A new `SettingsArtKit.svgIcon(d, color, viewBox, inset)`
parses an SVG `d` attribute with `PathParser` once (cached by string) and draws it with `drawPath` - still code,
no bitmap, consistent with this file's own rule.

**Bing is the one exception.** Simple Icons' current catalogue (checked at `@latest` and pinned `16.40.0`) has
no "bing" entry at all - a stale `icons/bing.svg` is still served by the CDN, but it is absent from the
maintained index, which reads as a past removal (plausibly trademark-related) rather than an oversight. Shipping
that file as if it were a reliable "real logo" source felt worse than being transparent about the gap, so Bing
keeps a plain, original, non-trademark-claiming glyph (unchanged from `webEngineBadges.md`) until a dependable
real-icon source for it turns up.

## Verification

`:feature-grid:testDebugUnitTest --tests SettingsArtW54Test` -> **BUILD SUCCESSFUL** (all six engines still
draw and stay mutually distinct, in both inks).
`:feature-grid:compileDebugKotlin` -> **BUILD SUCCESSFUL**.

## Not done

- Bing has no real-icon source confirmed available right now (see above) - revisit if Simple Icons (or another
  CC0/permissive source) adds it back.
- No bitmap/real-render assets were added - the five real icons are drawn from parsed vector path data, not a
  PNG or SVG asset bundled into resources.
