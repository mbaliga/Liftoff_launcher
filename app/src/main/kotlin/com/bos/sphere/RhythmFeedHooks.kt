package com.bos.sphere

import android.content.Context
import android.os.Build
import com.asystemofcells.rhythmfeed.RhythmFeedStore
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Liftoff as a producer of rhythm-feed/1 (docs/RHYTHM_FEED.md in mbaliga/Shared-Libraries-asoc; the store and provider are vendored in
 * app/src/main/java/com/asystemofcells/rhythmfeed). Three hourly counts of the person's own use of Liftoff, kept in the app's own storage
 * (excluded from backup with the other databases) and readable only by an app the person grants READ_RHYTHM_FEED to, such as Ebbflow.
 * Only totals per clock hour: never an app name, a package, a search text or anything else. Every write is off the main thread.
 */
object RhythmFeedHooks {
    const val HOME_RETURNS = "liftoff.home.returns"
    const val LAUNCHES = "liftoff.launches"
    const val SEARCHES = "liftoff.searches"
    const val UNIT = "count"
    const val CATEGORY = "device"
    const val ROLLUP = "sum"

    /** Key to label, in the order the feed lists them. */
    val SIGNALS: List<Pair<String, String>> = listOf(
        HOME_RETURNS to "Home screen returns",
        LAUNCHES to "Apps launched",
        SEARCHES to "Searches",
    )

    private val io: Executor by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "rhythm-feed").apply { isDaemon = true } } }
    @Volatile private var app: Context? = null
    @Volatile private var lastStopWasConfigChange = false

    /** From [LiftoffApplication.onCreate]: describes the three signals and connects the launch and Radar hooks. Not under the JVM test runtime. */
    fun install(context: Context) {
        if (Build.FINGERPRINT == "robolectric") return
        val ctx = context.applicationContext
        app = ctx
        io.execute {
            runCatching {
                val feed = RhythmFeedStore.get(ctx)
                SIGNALS.forEach { (key, label) -> feed.defineSignal(key, label, UNIT, CATEGORY, ROLLUP) }
            }
        }
        com.bos.sphere.core.launch.LaunchExecutor.onAppStarted = { count(LAUNCHES) }
        com.bos.sphere.feature.grid.RadarSearchEvents.onSearch = { count(SEARCHES) }
    }

    /** The home activity became visible ([MainActivity.onStart]); a recreate for a configuration change is not a return. */
    fun homeStarted() {
        if (countsAsReturn(lastStopWasConfigChange)) count(HOME_RETURNS)
        lastStopWasConfigChange = false
    }

    /** [MainActivity.onStop], with whether the activity is only being recreated. */
    fun homeStopped(changingConfigurations: Boolean) { lastStopWasConfigChange = changingConfigurations }

    /** An app started outside the launch layer (a motion gesture in the background service). */
    fun appLaunched() = count(LAUNCHES)

    internal fun countsAsReturn(lastStopWasConfigChange: Boolean): Boolean = !lastStopWasConfigChange

    private fun count(key: String) {
        val ctx = app ?: return
        val at = System.currentTimeMillis()
        io.execute { runCatching { RhythmFeedStore.get(ctx).addToHour(key, at, 1.0, UNIT) } }
    }
}
