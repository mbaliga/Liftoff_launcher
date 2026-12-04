# searchEngineReview (wave 66): a `/code-review` pass over `search-engine`, the first since the dock magnify waves

Source: with the device-only backlog surveyed as thin and the dock magnify/scroll code (5 straight fix waves) judged genuinely stable
now, a fresh `/code-review` pass was run over `search-engine` - a module that had no dedicated unit tests for its core evaluator at
all, and had not had this kind of pass since the project adopted it in wave 64.

## What was wrong

Three real issues, two of them correctness bugs with no coverage, one an efficiency gap:

1. **`FacetEvaluator.matches`'s `Not` guard returned `false` for every subject, not "too few", when negating a facet OR'd with lexical
   text.** `matches(Or(Facet, Term))` is always `true` (the neutral lexical leaf dominates an `Or`, by design - see the class KDoc's
   documented, *accepted* lossy-disjunction case). The `Not` branch's guard only checked `containsFacet(child)` before deciding to
   negate the whole subtree's evaluated result; for `Not(Or(Facet, Term))` that computes `!true == false`, unconditionally, for every
   subject - not the "too-few, never wrong" guarantee `matches`'s own KDoc and `hasLossyDisjunction`'s KDoc both promise, but flatly
   wrong (rejects everyone). A query like `-(gradle OR starred:true)` parses without any diagnostic and would silently return zero
   results from any host wired to `FacetEvaluator` directly (not `Matcher`, which evaluates lexical leaves for real and never has this
   problem). `Not` over a plain `And(Facet, Term)` was already correct - the neutral lexical leaf is identity under `AND`, so negating
   the whole evaluated subtree is sound there; the bug is specific to `Or`'s dominant-neutral behaviour meeting `Not`.
2. **`PaletteEngine.rank()` silently dropped any result with `pinnedLast = true`** instead of sorting it after every other result, which
   is `PaletteResult.pinnedLast`'s own documented contract ("sorted after every other result, never reordered"). `rank()` did
   `results.filter { !it.pinnedLast }` and never re-added the filtered rows. This was masked because the only current producer of
   `pinnedLast = true` (`WebFallback.row`) is appended in `finalList` *after* `rank()` runs, never through `rank()`'s own input - but any
   provider using the flag as its own KDoc invites would have its pinned row vanish outright.
3. **`SettingsIndex.match` rebuilt a `TextMatch.Target` (NFD normalize + regex split) for every entry title and keyword on every call**,
   unlike the sibling `AppMatcher`, which precomputes `Target`s once at construction specifically to avoid this per-keystroke cost. Pure
   efficiency; `SettingsIndex.all` is fixed bundled data, so the Targets can be built once.

## Decision: fix all three; reuse the existing `hasLossyDisjunction` helper rather than inventing a new one

For (1), the `Not` guard now also backs off to neutral (`true`) whenever `hasLossyDisjunction(node.child)` is true, not just when
`containsFacet` is false — `Evaluator.kt:84-92`. This reuses the already-exposed `hasLossyDisjunction` (added for exactly this family of
cases, just never wired into `Not`) instead of a new predicate, and preserves every previously-correct case: a bare negated facet or
term, and `Not` over an `And` mixing facet and lexical, are untouched because none of those are flagged lossy.

For (2), `rank()` now partitions pinned results out, sorts the rest as before, and appends the pinned ones at the end in their original
relative order — `Engine.kt:73-80`.

For (3), `SettingsIndex` now precomputes one `Entry(e, titleTarget, keywordTargets)` list at object-init time and `match()` reads from
it — `SettingsIndex.kt:54-63` — the same precompute-once pattern `AppMatcher` already uses (`Apps.kt:16-22`), not a new mechanism.

Verified: new tests in `EvaluatorW66Test.kt` (5 cases: the fixed lossy-negation case, confirmation it's still flagged lossy, and three
already-correct cases that must not regress — bare facet negation, `And`-mixed negation, bare term negation) and
`EngineRankW66Test.kt` (2 cases: one pinned row sorted to the end, several pinned rows all surviving in order). Both new test classes
fail with exactly 3 failures when the two production fixes are reverted (confirmed by temporarily reverting, rerunning, and restoring)
and pass clean restored. Full `:search-engine:test` is green. The `SettingsIndex` caching change is behaviour-preserving (same
`match()` output, just not rebuilt from scratch per call) and covered by the module's existing `SettingsProvider`/settings tests, which
still pass; no new test was added for it since it changes performance, not output.

## Not done

- `LauncherActionProvider`/`ShortcutProvider` have the same "rebuild `Target` per call" pattern the review flagged alongside
  `SettingsIndex` (same file set, same root cause) but were not touched this wave - `SettingsIndex` was the one the review traced and
  verified in depth; the other two are left as a known, lower-priority instance of the same gap.
- No device/real-host verification that any production `FieldRegistry` implementation actually constructs the `Not(Or(facet, text))`
  shape in practice (the bug was found by reading the evaluator against its own documented contract, not from a user-reported symptom)
  - this is a correctness fix for a real, reachable code path, not a confirmed field incident.
