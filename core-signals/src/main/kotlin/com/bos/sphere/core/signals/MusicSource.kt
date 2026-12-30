package com.bos.sphere.core.signals

import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock

/** Where a visualizer's music comes from; the app uses [AndroidMusicSource], previews [DemoMusicSource], tests their own. */
interface MusicSource {
    /** What the wallpaper is moved by right now. Read once per drawn frame, from any thread. */
    val state: MusicState
    /** Begins watching. [hear] false (no permission, or the user said no) only learns whether something plays. [onChange] runs, on any thread, when [state] changes. */
    fun start(hear: Boolean, onChange: () -> Unit)
    /** Ends watching and frees everything. Safe to call twice. */
    fun stop()
    /** Copies the newest reading into [out]; its beat is handed over once. Meaningful while [state] is [MusicState.Heard]. */
    fun latest(out: MusicFrame)
}

/** A made-up tune for previews: always playing, touches no audio at all. */
class DemoMusicSource : MusicSource {
    override val state = MusicState.Guided
    override fun start(hear: Boolean, onChange: () -> Unit) = Unit
    override fun stop() = Unit
    override fun latest(out: MusicFrame) = out.clear()
}

/**
 * The music the phone is playing, from any app.
 *
 * Whether something plays needs no permission ([AudioManager.isMusicActive] and the playback callback). What it sounds like comes from Android's own [Visualizer] on the output mix, which
 * hands an app a small, rough copy of the sound (1,024 eight-bit samples at a time) made for drawing. Android guards that with the microphone permission, because the mix can hold a voice
 * message; the microphone itself is never opened here, and each piece is turned into bar heights and overwritten by the next: nothing is kept, written or sent.
 *
 * It exists only between [start] and [stop] (the wallpaper is on screen) and the Visualizer only while something plays. All of it runs on a thread of its own.
 */
class AndroidMusicSource(context: Context, private val periodMs: Long = 33L) : MusicSource {
    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    @Volatile private var thread: HandlerThread? = null
    @Volatile private var handler: Handler? = null
    private var visualizer: Visualizer? = null
    private var spectrum: MusicSpectrum? = null
    private var samples = ByteArray(0)
    private val working = MusicFrame()
    private val newest = MusicFrame()
    private var lastRead = 0L
    private var lastSound = 0L
    private var hear = false
    @Volatile private var onChange: () -> Unit = {}

    @Volatile override var state: MusicState = MusicState.Quiet
        private set

    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) = check(again = true)
    }
    private val recheck = Runnable { check(again = false) }
    private val reading = object : Runnable {
        override fun run() { read(); if (visualizer != null) handler?.postDelayed(this, periodMs) }
    }

    override fun start(hear: Boolean, onChange: () -> Unit) {
        if (thread != null) return
        this.hear = hear; this.onChange = onChange
        val t = HandlerThread("music-visualizer").also { it.start() }
        val h = Handler(t.looper)
        thread = t; handler = h
        runCatching { audio?.registerAudioPlaybackCallback(playback, h) }
        h.post { check(again = false) }
    }

    override fun stop() {
        val t = thread ?: return
        runCatching { audio?.unregisterAudioPlaybackCallback(playback) }
        handler?.let { h -> h.removeCallbacksAndMessages(null); h.post { close() } }
        t.quitSafely()
        thread = null; handler = null; onChange = {}
        state = MusicState.Quiet
    }

    /** The system reports a change a moment before "is music playing" follows it, so a change is looked at twice. */
    private fun check(again: Boolean) {
        val playing = runCatching { audio?.isMusicActive == true }.getOrDefault(false)
        if (playing) {
            if (visualizer == null && hear) open()
            if (state == MusicState.Quiet) set(if (visualizer != null) MusicState.Heard else MusicState.Guided)
        } else { close(); set(MusicState.Quiet) }
        if (again) handler?.let { it.removeCallbacks(recheck); it.postDelayed(recheck, RECHECK_MS) }
    }

    private fun set(s: MusicState) { if (thread != null && state != s) { state = s; onChange() } }

    private fun open() {
        // Refused (no permission after all, another app holds it, a phone without the effect): the wallpaper is guided instead.
        val v = runCatching { Visualizer(OUTPUT_MIX) }.getOrNull() ?: return
        val ok = runCatching {
            v.setEnabled(false)
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[1].coerceAtMost(CAPTURE))
            v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED)
            v.setEnabled(true) == Visualizer.SUCCESS
        }.getOrDefault(false)
        if (!ok) { runCatching { v.release() }; return }
        samples = ByteArray(v.captureSize); spectrum = MusicSpectrum(v.captureSize); visualizer = v
        lastRead = SystemClock.elapsedRealtime(); lastSound = lastRead
        handler?.post(reading)
    }

    private fun close() {
        handler?.removeCallbacks(reading)
        visualizer?.let { v -> runCatching { v.setEnabled(false) }; runCatching { v.release() } }
        visualizer = null; spectrum = null
        synchronized(newest) { newest.clear() }
    }

    private fun read() {
        val v = visualizer ?: return; val s = spectrum ?: return
        val now = SystemClock.elapsedRealtime()
        if (runCatching { v.getWaveForm(samples) }.getOrDefault(Visualizer.ERROR) != Visualizer.SUCCESS) return
        s.read(samples, v.samplingRate / 1000, ((now - lastRead) / 1000f).coerceIn(0.001f, 0.25f), working)
        lastRead = now
        if (working.level > 0f) lastSound = now
        synchronized(newest) { val beat = newest.beat; newest.copyFrom(working); if (beat > newest.beat) newest.beat = beat }
        // Playing, but nothing arrives: the volume is at zero or the sound takes a road the mix does not see (some headphones and hi-res modes).
        if (state != MusicState.Quiet) set(if (now - lastSound > DEAF_AFTER_MS) MusicState.Guided else MusicState.Heard)
    }

    override fun latest(out: MusicFrame) { synchronized(newest) { out.copyFrom(newest); newest.beat = 0f } }

    private companion object {
        const val OUTPUT_MIX = 0
        const val CAPTURE = 1024
        const val RECHECK_MS = 700L
        const val DEAF_AFTER_MS = 4_000L
    }
}
