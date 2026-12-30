package com.bos.sphere.core.signals

/**
 * How another part of Liftoff can steer the Music visualizer wallpapers from outside, for instance a live reading that another app shares with permission.
 * A publisher calls [publish] with its own name and a level of 0..1 (0 = calm and dim, 1 = lively and bright) as often as it has a new one, and [clear] when it
 * stops. A level older than [STALE_MS] is ignored, so a publisher that dies never leaves the wallpaper stuck. With several publishers the newest level wins.
 *
 * With music playing the level scales the movement and the light ([VisualizerMix]); with nothing playing it moves the wallpaper alone. Nothing is stored, nothing
 * leaves the phone, and nothing here knows what the level means: whether a source may drive the wallpaper is the publisher's own setting and permission.
 * Safe to call from any thread.
 */
object WallpaperDrive {
    const val STALE_MS = 10_000L

    private class Sample(val level: Float, val atMs: Long)

    private val samples = HashMap<String, Sample>()
    private val listeners = LinkedHashSet<() -> Unit>()

    /** Replaced by tests; the app's clock counts through sleep, so a level from before the phone slept is stale. */
    @Volatile var clock: () -> Long = { android.os.SystemClock.elapsedRealtime() }

    fun publish(source: String, level: Float) {
        if (level.isNaN()) return
        val wake = synchronized(samples) {
            samples[source] = Sample(level.coerceIn(0f, 1f), clock())
            listeners.toList()
        }
        wake.forEach { it() }
    }

    fun clear(source: String) { synchronized(samples) { samples.remove(source) } }

    /** The level in force, or null when nobody has published one in the last [STALE_MS]. */
    fun level(): Float? = synchronized(samples) {
        val now = clock()
        samples.values.filter { now - it.atMs in 0..STALE_MS }.maxByOrNull { it.atMs }?.level
    }

    /** [onLevel] runs on the publisher's thread at every level: a visualizer that has come to rest uses it to wake up. */
    fun addListener(onLevel: () -> Unit) { synchronized(samples) { listeners += onLevel } }
    fun removeListener(onLevel: () -> Unit) { synchronized(samples) { listeners -= onLevel } }

    fun resetForTest() { synchronized(samples) { samples.clear(); listeners.clear() } }
}
