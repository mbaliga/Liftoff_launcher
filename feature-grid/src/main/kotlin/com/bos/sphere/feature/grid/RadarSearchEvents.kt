package com.bos.sphere.feature.grid

/**
 * Rhythm feed (docs/RHYTHM_FEED.md in mbaliga/Shared-Libraries-asoc): Radar says that a search started, and nothing else. A search
 * starts each time the query goes from empty to typed in one opening of Radar; the text itself is never passed on.
 */
object RadarSearchEvents {
    /** Set by the app; null in tests and in builds that do not keep a feed. */
    @Volatile var onSearch: (() -> Unit)? = null

    internal fun searched() { onSearch?.let { runCatching { it() } } }
}
