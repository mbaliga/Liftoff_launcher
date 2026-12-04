package dev.aarso.search.palette

import org.junit.Assert.assertEquals
import org.junit.Test

private fun result(id: String, score: Double, pinnedLast: Boolean = false) =
    PaletteResult(id, "test", PaletteScope.Everything, id, score = score, actions = emptyList(), pinnedLast = pinnedLast, learn = false)

/**
 * Wave 66: [PaletteEngine.rank] used to `filter { !it.pinnedLast }` and never put the filtered-out
 * rows back, so a `pinnedLast = true` result from a provider (not just the engine's own web
 * fallback, which is appended separately in [PaletteEngine.finalList] after rank runs) silently
 * disappeared instead of being sorted after every other result, as [PaletteResult.pinnedLast]'s own
 * contract promises.
 */
class EngineRankW66Test {
    private val engine = PaletteEngine(ProviderRegistry())

    @Test fun W66_aPinnedLastResultIsSortedAfterEveryOtherResultNotDropped() {
        val low = result("low", score = 0.2)
        val high = result("high", score = 0.9)
        val pinned = result("pinned", score = 0.99, pinnedLast = true)
        val ranked = engine.rank(listOf(low, pinned, high))
        assertEquals(listOf("high", "low", "pinned"), ranked.map { it.id })
    }

    @Test fun W66_severalPinnedLastResultsAllSurviveAtTheEnd() {
        val a = result("a", score = 0.5)
        val p1 = result("p1", score = 1.0, pinnedLast = true)
        val p2 = result("p2", score = 1.0, pinnedLast = true)
        val ranked = engine.rank(listOf(p1, a, p2))
        assertEquals(listOf("a", "p1", "p2"), ranked.map { it.id })
    }
}
