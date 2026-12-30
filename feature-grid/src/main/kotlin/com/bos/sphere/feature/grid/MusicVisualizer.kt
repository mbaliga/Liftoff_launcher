package com.bos.sphere.feature.grid

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bos.sphere.core.data.MediaNow
import com.bos.sphere.core.data.RadarIntensity
import com.bos.sphere.core.data.VisualizerColours
import com.bos.sphere.core.data.VisualizerSpec
import com.bos.sphere.core.design.HyleColors
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.rememberMotionPrefs
import com.bos.sphere.core.quality.HomeLegibility
import com.bos.sphere.core.signals.AndroidMusicSource
import com.bos.sphere.core.signals.GuidedMusic
import com.bos.sphere.core.signals.MusicFrame
import com.bos.sphere.core.signals.MusicSource
import com.bos.sphere.core.signals.MusicState
import com.bos.sphere.core.signals.VisualizerMix
import com.bos.sphere.core.signals.WallpaperDrive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The pace of the visualizers, in one place. */
internal object VisualizerPace {
    /** 30 frames a second: the readings come no faster, and the easing carries the rest. */
    const val FRAME_MS = 33L
    /** Battery saver: 15 frames a second, and painters draw their lighter version. */
    const val SAVER_FRAME_MS = 66L
    /** Woken a little early, so that the frame it lands on is the one it aimed for. */
    const val LEAD_MS = 8L

    fun frameMs(saver: Boolean) = if (saver) SAVER_FRAME_MS else FRAME_MS
    fun strength(i: RadarIntensity) = if (i == RadarIntensity.Subtle) 0.55f else 1f
}

/** Tests and previews put their own music here; null = the phone's. */
internal val LocalMusicSource = staticCompositionLocalOf<(() -> MusicSource)?> { null }

/** The microphone permission right now; read again when the app comes back, since it can change in Settings. */
@Composable
internal fun rememberMayHear(): Boolean {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    fun read() = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var may by remember { mutableStateOf(read()) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) may = read() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return may
}

/** The colours in force; the album's colour is looked up only while [VisualizerColours.Cover] is chosen, off the main thread. */
@Composable
internal fun rememberVisualizerInk(colours: VisualizerColours, dark: Boolean, watch: Boolean): VisualizerInk {
    val accent = HyleTheme.accent.toArgb()
    var cover by remember { mutableStateOf<Int?>(null) }
    if (colours == VisualizerColours.Cover && watch) LaunchedEffect(Unit) {
        MediaNow.info.collect { i -> cover = i?.artwork?.let { a -> withContext(Dispatchers.Default) { CoverColour.of(a) } } ?: if (i == null) cover else null }
    }
    val c = if (colours == VisualizerColours.Cover) cover else null
    return remember(colours, accent, c, dark) { VisualizerInk.of(colours, accent, c, dark) }
}

/** The painter in use; the size decides it, and only the draw phase knows the size. */
private class PainterSlot { var painter: MusicPainter? = null }

/**
 * The Music visualizer wallpaper (docs/decisions/musicVisualizers.md). It follows the phone's music while it is on screen: [hear] with the permission, it moves to the sound itself; without either,
 * to a steady movement for as long as something plays. With nothing playing it settles within a few seconds and then neither draws nor wakes until music or [WallpaperDrive] calls. It stops, and lets
 * go of the sound, the moment the launcher is not in front. Reduced motion, or [animate] false (thumbnails, Radar, the Settings backdrop), is one fixed picture and touches no audio.
 */
@Composable
internal fun MusicVisualizer(spec: VisualizerSpec, hear: Boolean, intensity: RadarIntensity, modifier: Modifier = Modifier, dark: Boolean = isDarkSurface(), baseFill: Boolean = true, animate: Boolean = true) {
    val ctx = LocalContext.current
    val still = rememberMotionPrefs().reduced || !animate
    val lite = rememberBatterySaver() && !still
    val active = rememberRadarActive()
    val mayHear = rememberMayHear()
    val running = active && !still
    if (running) DisposableEffect(Unit) { MediaNow.start(ctx); onDispose { MediaNow.stop() } }
    val ink = rememberVisualizerInk(spec.colours, dark, running)
    val mix = remember(spec.style, still) { VisualizerMix().also { if (still) it.pose() } }
    val slot = remember { PainterSlot() }
    val tick = remember { mutableLongStateOf(0L) }
    val injected = LocalMusicSource.current
    if (running) LaunchedEffect(mix, hear && mayHear, lite, injected) {
        val source = injected?.invoke() ?: AndroidMusicSource(ctx, VisualizerPace.frameMs(lite))
        val wake = Channel<Unit>(Channel.CONFLATED)
        val onLevel: () -> Unit = { wake.trySend(Unit) }
        source.start(hear && mayHear) { wake.trySend(Unit) }
        WallpaperDrive.addListener(onLevel)
        try {
            val heard = MusicFrame()
            var song = Int.MIN_VALUE; var guide = GuidedMusic(0); var t = 0f
            var last = infiniteFrameNanos()
            while (true) {
                delay(VisualizerPace.frameMs(lite) - VisualizerPace.LEAD_MS)
                val now = infiniteFrameNanos()
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.1f); last = now
                val outside = WallpaperDrive.level()
                val input: MusicFrame? = when (source.state) {
                    MusicState.Quiet -> null
                    MusicState.Heard -> heard.also { source.latest(it) }
                    MusicState.Guided -> {
                        val s = MediaNow.info.value?.let { (it.title + "\u0000" + it.artist).hashCode() } ?: 0
                        if (s != song) { song = s; guide = GuidedMusic(s) }
                        t += dt; heard.also { guide.read(t, it) }
                    }
                }
                mix.step(input, outside, dt)
                slot.painter?.step(mix, dt)
                tick.longValue = now
                if (input == null && outside == null && mix.settled) { wake.receive(); last = infiniteFrameNanos() }
            }
        } finally {
            WallpaperDrive.removeListener(onLevel)
            source.stop()
        }
    }
    Box(
        modifier.fillMaxSize().clearAndSetSemantics { }.testTag(MUSIC_VISUALIZER_TAG).drawWithCache {
            val painter = MusicPainter.of(spec.style, VisualizerCanvas(size.width, size.height, density, ink, lite)).also { it.prime(mix); slot.painter = it }
            val grain = GrainPainter(size.width, size.height)
            val strength = VisualizerPace.strength(intensity)
            onDrawBehind {
                tick.longValue // read here and only here: a tick redraws, and never recomposes
                if (baseFill) drawRect(if (dark) Color.Black else Color(0xFFF3F3F6))
                val c = drawContext.canvas.nativeCanvas
                painter.draw(c, mix, strength)
                if (!lite) grain.draw(c, if (dark) 0.9f * strength else 0.3f)
            }
        },
    )
}
internal const val MUSIC_VISUALIZER_TAG = "music-visualizer"

/** The colours text can land on over a visualizer at a loud moment, for the legibility check (NFR-15), read from the real painter as [BackgroundSamples] does for the signal wallpapers. */
internal object VisualizerSamples {
    private const val W = 120; private const val H = 240; private const val SCALE = 0.29f

    fun colors(spec: VisualizerSpec, ink: VisualizerInk, intensity: RadarIntensity): List<Int> {
        val out = ArrayList<Int>()
        val base = if (ink.dark) 0xFF000000.toInt() else 0xFFF3F3F6.toInt()
        for ((amount, at) in listOf(1f to 41.3f, 0.8f to 77f)) {
            val b = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b); c.drawColor(base)
            val mix = VisualizerMix().also { it.pose(amount, at) }
            MusicPainter.of(spec.style, VisualizerCanvas(W.toFloat(), H.toFloat(), SCALE, ink, false)).also { it.prime(mix) }.draw(c, mix, VisualizerPace.strength(intensity))
            val px = IntArray(W * H); b.getPixels(px, 0, W, 0, 0, W, H)
            out += patches(px, W, H, base)
            b.recycle()
        }
        return out
    }

    /** The mean colour of every patch about the size of a letter: a hairline behind a word matters as much as the light it adds there, not as its own full colour. */
    fun patches(px: IntArray, w: Int, h: Int, base: Int, step: Int = 6): List<Int> {
        val out = ArrayList<Int>()
        var y = 0
        while (y + step <= h) {
            var x = 0
            while (x + step <= w) {
                var r = 0; var g = 0; var b = 0
                for (j in 0 until step) for (i in 0 until step) { val p = px[(y + j) * w + x + i]; r += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255 }
                val n = step * step
                val c = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
                if (c != base) out += c
                x += step
            }
            y += step
        }
        return if (out.isEmpty()) listOf(base) else out
    }
}

/** The scrim over a visualizer, worked out off the main thread when the choice changes. */
@Composable
internal fun rememberVisualizerScrim(spec: VisualizerSpec, intensity: RadarIntensity, dark: Boolean): HomeLegibility.Plan {
    var plan by remember { mutableStateOf(HomeLegibility.Plan(0xFF000000.toInt(), 0.0, true)) }
    val texts = listOf(HyleColors.InkBright.toArgb(), HyleColors.Ink.toArgb())
    val ink = rememberVisualizerInk(spec.colours, dark, watch = false)
    LaunchedEffect(spec, intensity, dark, texts, ink) {
        plan = withContext(Dispatchers.Default) { HomeLegibility.plan(texts, runCatching { VisualizerSamples.colors(spec, ink, intensity) }.getOrDefault(emptyList())) }
        LegibilityReport.line = HomeLegibility.describe(spec.style.label, plan)
    }
    return plan
}
