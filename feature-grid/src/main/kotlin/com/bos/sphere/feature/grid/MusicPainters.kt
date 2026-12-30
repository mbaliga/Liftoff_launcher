package com.bos.sphere.feature.grid

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import com.bos.sphere.core.data.VisualizerColours
import com.bos.sphere.core.data.VisualizerStyle
import com.bos.sphere.core.signals.VisualizerMix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The six Music visualizers (docs/decisions/musicVisualizers.md), plain android.graphics drawing like the living wallpapers: everything that depends only on the size is built once,
 * a frame moves numbers in arrays that already exist, and nothing blurs, layers or allocates. Each draws at rest too: with no music the picture is quiet, not empty.
 */

private const val TAU = (2.0 * PI).toFloat()

/** The colours of a visualizer as one ramp, quiet (0) to loud (1). On a light surface the ramp runs from pale to deep, since light cannot be added there. */
internal class VisualizerInk(low: Int, mid: Int, high: Int, hot: Int, val dark: Boolean) {
    private val ramp: IntArray = run {
        val s = intArrayOf(low, mid, high, hot)
        IntArray(STEPS) { i ->
            val x = i / (STEPS - 1f) * (s.size - 1); val k = x.toInt().coerceAtMost(s.size - 2)
            lerp(s[k], s[k + 1], x - k)
        }
    }

    /** The colour at [u] 0..1 with alpha [a] 0..1. */
    fun at(u: Float, a: Float = 1f): Int = (ramp[(u.coerceIn(0f, 1f) * (STEPS - 1) + 0.5f).toInt()] and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)

    companion object {
        private const val STEPS = 64

        fun lerp(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = (((a ushr s) and 255) + (((b ushr s) and 255) - ((a ushr s) and 255)) * t + 0.5f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        private fun shifted(c: Int, hue: Float, sat: Float, value: Float): Int {
            val h = FloatArray(3); Color.colorToHSV(c, h)
            h[0] = (h[0] + hue + 360f) % 360f; h[1] = (h[1] * sat).coerceIn(0f, 1f); h[2] = (h[2] * value).coerceIn(0f, 1f)
            return Color.HSVToColor(h)
        }

        /** [accent] is the theme's; [cover] the leading colour of the playing album's cover, or null when there is none to read. */
        fun of(colours: VisualizerColours, accent: Int, cover: Int?, dark: Boolean): VisualizerInk {
            val from = if (colours == VisualizerColours.Cover) cover ?: accent else accent
            val s = when (colours) {
                VisualizerColours.Accent, VisualizerColours.Cover -> intArrayOf(shifted(from, -24f, 1.35f, 0.50f), shifted(from, 0f, 1.15f, 1f), lerp(shifted(from, 20f, 1f, 1f), 0xFFFFFF, 0.34f), lerp(shifted(from, 26f, 1f, 1f), 0xFFFFFF, 0.82f))
                VisualizerColours.Ember -> intArrayOf(0x641433, 0xDE4438, 0xFFAE62, 0xFFF0DA)
                VisualizerColours.Tide -> intArrayOf(0x0B3D66, 0x1C9DB6, 0x93EBDC, 0xEFFFFB)
                VisualizerColours.Mono -> intArrayOf(0x4B4F5B, 0x969CAA, 0xD6D9E1, 0xFFFFFF)
            }
            if (dark) return VisualizerInk(s[0], s[1], s[2], s[3], true)
            return VisualizerInk(lerp(s[1], 0xFFFFFF, 0.45f), s[1], lerp(s[1], s[0], 0.6f), lerp(s[0], 0x101016, 0.45f), false)
        }
    }
}

/** What a painter is built for: a size, the colours, and whether to draw the lighter version (battery saver). */
internal class VisualizerCanvas(val w: Float, val h: Float, val dp: Float, val ink: VisualizerInk, val lite: Boolean) {
    val portrait: Boolean get() = h > w
    val short: Float get() = min(w, h)
    val dark: Boolean get() = ink.dark
}

internal abstract class MusicPainter(protected val g: VisualizerCanvas) {
    protected val w = g.w
    protected val h = g.h
    protected val dp = g.dp
    protected val ink = g.ink
    private val light = if (g.dark) PorterDuffXfermode(PorterDuff.Mode.ADD) else null

    /** Moves the painter's own memory (peaks, rings, the groove) on by [dt] seconds; 0 leaves it. */
    abstract fun step(m: VisualizerMix, dt: Float)
    /** Draws the frame. [strength] 0..1 is the Intensity choice. */
    abstract fun draw(c: Canvas, m: VisualizerMix, strength: Float)

    /** Fills the memory as if the moment in [m] had been playing for a while, for a still picture. */
    open fun prime(m: VisualizerMix) { repeat(60) { step(m, 1f / 20f) } }

    protected fun line(width: Float, glow: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; if (glow && light != null) xfermode = light
    }
    /** For a curve drawn as many short pieces: square ends, so that the joins do not add up to bright beads. */
    protected fun curve(width: Float) = line(width).apply { strokeCap = Paint.Cap.BUTT }
    protected fun fill(s: Shader? = null, glow: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; shader = s; if (glow && light != null) xfermode = light }
    protected fun alpha(a: Float) = (a * 255f + 0.5f).toInt().coerceIn(0, 255)

    companion object {
        fun of(style: VisualizerStyle, g: VisualizerCanvas): MusicPainter = when (style) {
            VisualizerStyle.Gantry -> GantryPainter(g)
            VisualizerStyle.Slipstream -> SlipstreamPainter(g)
            VisualizerStyle.Wormhole -> WormholePainter(g)
            VisualizerStyle.Globe -> GlobePainter(g)
            VisualizerStyle.Groove -> GroovePainter(g)
            VisualizerStyle.Cells -> CellsPainter(g)
        }
    }
}

// ------------------------------------------------------------------------------------------------ Gantry

/**
 * Gantry: a launch tower of slanted rungs. The low notes stand in the middle and the high ones step out to both sides; each column climbs with its note, and the top rung stays behind,
 * lifts off with the push it was given and burns out.
 */
internal class GantryPainter(g: VisualizerCanvas) : MusicPainter(g) {
    private val half = (w / 2f / ((if (g.lite) 21f else 15f) * dp)).toInt().coerceIn(8, 40)
    private val pitch = w / 2f / half
    private val gap = (if (g.lite) 10f else 7f) * dp
    private val reach = h * (if (g.portrait) 0.52f else 0.72f)
    private val rungs = (reach / gap).toInt()
    private val base = h - 10f * dp
    private val len = pitch * 0.30f
    private val slant = len * 0.62f
    /** Six groups by height, each one draw call. */
    private val groups = Array(GROUPS) { FloatArray((rungs / GROUPS + 2) * half * 2 * 4) }
    private val counts = IntArray(GROUPS)
    private val ghost = FloatArray(rungs * half * 2 * 4)
    private var ghosts = 0
    private val paints = Array(GROUPS) { line((1.7f + 1.5f * it / (GROUPS - 1)) * dp) }
    private val ghostPaint = line(1.2f * dp, glow = false)
    private val peakPaint = line(2.4f * dp)
    private val peak = FloatArray(half); private val speed = FloatArray(half); private val life = FloatArray(half)
    private val floor = fill(LinearGradient(0f, h - reach, 0f, h, intArrayOf(ink.at(0.16f, 0f), ink.at(0.16f, 0.07f), ink.at(0.2f, 0.26f), ink.at(0.28f, 0.62f)), floatArrayOf(0f, 0.4f, 0.75f, 1f), Shader.TileMode.CLAMP))

    init {
        // The empty tower: what stands there when nothing plays.
        for (i in 0 until half) {
            val u = i / (half - 1f)
            val n = (rungs * (0.16f + 0.62f * (1f - u).pow(1.6f) * (0.86f + 0.14f * cos(i * 2.4f)))).toInt()
            for (k in 0 until n) { ghosts = put(ghost, ghosts, i, base - k * gap, -1f); ghosts = put(ghost, ghosts, i, base - k * gap, 1f) }
        }
    }

    private fun put(a: FloatArray, at: Int, i: Int, y: Float, side: Float): Int {
        if (at + 4 > a.size) return at
        val x = w / 2f + side * (i + 0.5f) * pitch
        a[at] = x - len; a[at + 1] = y + slant / 2f; a[at + 2] = x + len; a[at + 3] = y - slant / 2f
        return at + 4
    }

    private fun height(m: VisualizerMix, i: Int): Float { val u = i / (half - 1f); return m.at(u) * (1f - 0.25f * u) }

    override fun step(m: VisualizerMix, dt: Float) {
        for (i in 0 until half) {
            val v = height(m, i)
            life[i] = max(0f, life[i] - dt * 0.9f)
            speed[i] -= dt * 0.9f
            peak[i] += speed[i] * dt
            if (v >= peak[i] || life[i] <= 0f) {
                val push = v - peak[i]
                peak[i] = v
                speed[i] = if (push > 0.02f && life[i] > 0f || push > 0.1f) min(0.62f, 0.18f + push * 1.1f) else 0f
                life[i] = if (v > 0.03f) 1f else 0f
            }
        }
    }

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        floor.alpha = alpha(strength * (0.35f + 0.4f * m.bass + 0.25f * m.pulse) * (if (g.dark) 1f else 0.4f)); c.drawRect(0f, h - reach, w, h, floor)
        ghostPaint.color = ink.at(0.45f, strength * (if (g.dark) 0.13f else 0.16f)); c.drawLines(ghost, 0, ghosts, ghostPaint)
        counts.fill(0)
        for (i in 0 until half) {
            val n = height(m, i) * rungs
            for (k in 0 until n.toInt().coerceAtMost(rungs)) {
                val b = (k * GROUPS / rungs).coerceAtMost(GROUPS - 1)
                val y = base - k * gap
                counts[b] = put(groups[b], counts[b], i, y, -1f); counts[b] = put(groups[b], counts[b], i, y, 1f)
            }
        }
        for (b in 0 until GROUPS) {
            if (counts[b] == 0) continue
            val u = b / (GROUPS - 1f)
            paints[b].color = ink.at(0.16f + 0.66f * u, strength * (if (g.dark) 0.70f + 0.18f * u else 0.55f))
            c.drawLines(groups[b], 0, counts[b], paints[b])
        }
        for (i in 0 until half) {
            if (life[i] <= 0.02f) continue
            val y = base - peak[i] * rungs * gap - gap
            peakPaint.color = ink.at(0.95f, strength * life[i] * 0.85f)
            for (s in SIDES) { val x = w / 2f + s * (i + 0.5f) * pitch; c.drawLine(x - len * 1.15f, y + slant * 0.58f, x + len * 1.15f, y - slant * 0.58f, peakPaint) }
        }
    }

    private companion object { const val GROUPS = 6; val SIDES = floatArrayOf(-1f, 1f) }
}

// ------------------------------------------------------------------------------------------------ Slipstream

/** Slipstream: three ribbons of fine lines, low, middle and high notes, that swell with their notes and fold over themselves; where the lines cross they brighten. */
internal class SlipstreamPainter(g: VisualizerCanvas) : MusicPainter(g) {
    private val lines = if (g.lite) 9 else 20
    private val points = if (g.lite) 30 else 60
    private val span = hypot(w, h) * 1.06f
    private val tilt = if (g.portrait) -24f else -9f
    private val seg = FloatArray((points - 1) * 4)
    private val paints = Array(3) { k ->
        val s = LinearGradient(-span / 2f, 0f, span / 2f, 0f,
            intArrayOf(ink.at(0.06f + 0.10f * k, 0.6f), ink.at(0.26f + 0.10f * k, 1f), ink.at(0.50f + 0.16f * k, 1f), ink.at(0.30f + 0.10f * k, 1f), ink.at(0.08f, 0.45f)),
            floatArrayOf(0f, 0.28f, 0.55f, 0.8f, 1f), Shader.TileMode.CLAMP)
        curve((if (g.lite) 1.6f else 1.15f) * dp).apply { shader = s }
    }
    private val size = if (g.portrait) h * 0.115f else h * 0.24f

    override fun step(m: VisualizerMix, dt: Float) = Unit

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        c.save(); c.translate(w / 2f, h * 0.54f); c.rotate(tilt)
        val t = m.flow
        for (k in 0 until 3) {
            val v = when (k) { 0 -> m.bass; 1 -> m.mid; else -> m.treble }
            val y0 = (k - 1) * size * 1.05f
            val sway = size * (0.42f + 1.05f * v)
            val wide = size * (0.55f + 1.7f * v + 0.45f * m.pulse * (if (k == 0) 1f else 0.4f))
            val f = 1.15f + 0.5f * k
            val a = strength * (if (g.dark) 0.26f + 0.40f * v + 0.08f * m.level else 0.34f + 0.3f * v) * (if (g.lite) 1.5f else 1f)
            paints[k].alpha = alpha(a)
            for (j in 0 until lines) {
                val q = j / (lines - 1f) - 0.5f
                var px = 0f; var py = 0f
                for (i in 0 until points) {
                    val u = i / (points - 1f)
                    val x = (u - 0.5f) * span
                    val fold = sin(u * TAU * f * 0.5f + t * (0.42f + 0.13f * k) + k * 2.1f + q * 1.25f)
                    val y = y0 + sway * sin(u * TAU * f * 0.72f - t * (0.55f + 0.17f * k) + k * 1.7f + q * 0.55f) +
                        q * wide * (0.25f + fold) + m.wave[(i * 2 + k * 5) % m.wave.size] * size * 0.30f * (0.35f + abs(q))
                    if (i > 0) { val n = (i - 1) * 4; seg[n] = px; seg[n + 1] = py; seg[n + 2] = x; seg[n + 3] = y }
                    px = x; py = y
                }
                c.drawLines(seg, 0, seg.size, paints[k])
            }
        }
        c.restore()
    }
}

// ------------------------------------------------------------------------------------------------ Wormhole

/** Wormhole: rings that fly out of the far end. Each keeps the shape the music had when it was born, so the last few seconds are the walls. */
internal class WormholePainter(g: VisualizerCanvas) : MusicPainter(g) {
    private val rings = if (g.lite) 14 else 26
    private val sides = if (g.lite) 45 else 100
    private val shape = Array(rings + 1) { FloatArray(SPOKES) }
    private val loud = FloatArray(rings + 1)
    private var newest = 0
    private var travel = 0f
    private var lastFlow = Float.NaN
    private val near = hypot(w, h) * 0.66f
    private val far = g.short * 0.022f
    private val stretch = if (g.portrait) 1.22f else 0.86f
    private val cs = FloatArray(sides + 1) { cos(TAU * it / sides) }
    private val sn = FloatArray(sides + 1) { sin(TAU * it / sides) }
    /** A soft square rather than a circle. */
    private val soft = FloatArray(sides + 1) { (abs(cs[it]).pow(2.7f) + abs(sn[it]).pow(2.7f)).pow(-1f / 2.7f) }
    private val x0 = FloatArray(sides + 1); private val y0 = FloatArray(sides + 1); private val x1 = FloatArray(sides + 1); private val y1 = FloatArray(sides + 1)
    private val seg = FloatArray(sides * 4)
    private val wall = FloatArray((sides / RIB + 1) * 4)
    private val ring = curve(dp); private val rib = curve(0.9f * dp)
    private val glow = fill(RadialGradient(0f, 0f, 1f, intArrayOf(ink.at(0.72f, 0.95f), ink.at(0.34f, 0.45f), ink.at(0.18f, 0.14f), ink.at(0.1f, 0f)), floatArrayOf(0f, 0.26f, 0.6f, 1f), Shader.TileMode.CLAMP))

    override fun prime(m: VisualizerMix) {
        for (r in 0..rings) { newest = r; record(m, 1f - 0.35f * abs(sin(r * 0.8f)), r) }
        travel = 0.4f
    }

    private fun record(m: VisualizerMix, k: Float = 1f, shift: Int = 0) {
        val s = shape[newest]
        for (i in 0 until SPOKES) {
            val u = ((i + shift * 0.6f) / (SPOKES - 1f)).let { if (it > 1f) 2f - it else it }
            s[i] = (0.25f * m.at(u - 0.05f) + 0.5f * m.at(u) + 0.25f * m.at(u + 0.05f)) * k
        }
        loud[newest] = (0.25f + 0.85f * m.level) * k * m.awake.coerceAtLeast(0.55f) + 0.55f * m.pulse
    }

    override fun step(m: VisualizerMix, dt: Float) {
        if (lastFlow.isNaN()) lastFlow = m.flow
        travel += (m.flow - lastFlow).coerceIn(0f, 0.2f) * 4.2f; lastFlow = m.flow
        while (travel >= 1f) { travel -= 1f; newest = (newest + 1) % (rings + 1); record(m) }
    }

    /** The outline of the ring [i] places out from the far end, into [x], [y]. */
    private fun outline(i: Int, m: VisualizerMix, x: FloatArray, y: FloatArray): Float {
        val p = (i + travel) / rings
        val s = shape[(newest - i + rings + 1) % (rings + 1)]
        val r = far * (near / far).pow(p)
        val a = 0.55f * p + m.flow * 0.045f
        val ca = cos(a); val sa = sin(a)
        val drift = (1f - p) * g.short * 0.13f
        val cx = w / 2f + drift * sin(m.flow * 0.21f); val cy = h * 0.52f + drift * cos(m.flow * 0.17f)
        for (k in 0..sides) {
            val half = abs(((k * 2f / sides) + 0.5f) % 2f - 1f)         // 0 at one side, 1 at the other: the two halves mirror
            val q = half * (SPOKES - 1); val q0 = q.toInt().coerceAtMost(SPOKES - 2); val e = q - q0; val v = s[q0] + (s[q0 + 1] - s[q0]) * e * e * (3f - 2f * e)
            val rr = r * soft[k] * (0.80f + 0.42f * v)
            val dx = cs[k] * rr; val dy = sn[k] * rr * stretch
            x[k] = cx + dx * ca - dy * sa; y[k] = cy + dx * sa + dy * ca
        }
        return p
    }

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        c.save(); val gr = g.short * (0.13f + 0.10f * m.pulse + 0.05f * m.level)
        c.translate(w / 2f + g.short * 0.13f * sin(m.flow * 0.21f), h * 0.52f + g.short * 0.13f * cos(m.flow * 0.17f)); c.scale(gr, gr)
        glow.alpha = alpha(strength * (if (g.dark) 0.30f + 0.5f * m.pulse + 0.2f * m.bass else 0.25f)); c.drawCircle(0f, 0f, 1f, glow); c.restore()
        for (i in 0 until rings) {
            val p = outline(i, m, x1, y1)
            val l = loud[(newest - i + rings + 1) % (rings + 1)].coerceIn(0f, 1f)
            val fade = min(1f, p * 5f) * (1f - p.pow(5f) * 0.8f)
            for (k in 0 until sides) { val n = k * 4; seg[n] = x1[k]; seg[n + 1] = y1[k]; seg[n + 2] = x1[k + 1]; seg[n + 3] = y1[k + 1] }
            ring.strokeWidth = (0.6f + 1.5f * p + 1.9f * p * l) * dp
            ring.color = ink.at(0.58f - 0.42f * p + 0.42f * l * l, strength * fade * (if (g.dark) 0.16f + 0.74f * l * l else 0.32f + 0.4f * l))
            c.drawLines(seg, 0, seg.size, ring)
            if (i > 0) {
                var n = 0; var k = 0
                while (k < sides) { wall[n] = x0[k]; wall[n + 1] = y0[k]; wall[n + 2] = x1[k]; wall[n + 3] = y1[k]; n += 4; k += RIB }
                rib.color = ink.at(0.4f, strength * fade * (0.10f + 0.30f * m.treble * l + 0.08f * l)); c.drawLines(wall, 0, n, rib)
            }
            x1.copyInto(x0); y1.copyInto(y0)
        }
    }

    private companion object { const val SPOKES = 9; const val RIB = 5 }
}

// ------------------------------------------------------------------------------------------------ Globe

/** Globe: points spread evenly on a sphere, as Liftoff's own globe spreads its apps, turning slowly. Low notes lift the equator, high notes the poles; a beat throws off a shell. */
internal class GlobePainter(g: VisualizerCanvas) : MusicPainter(g) {
    private val n = if (g.lite) 340 else 1100
    private val ux = FloatArray(n); private val uy = FloatArray(n); private val uz = FloatArray(n)
    private val reads = FloatArray(n); private val lobe = FloatArray(n)
    private val radius = if (g.portrait) w * 0.40f else h * 0.36f
    private val cx = w / 2f; private val cy = h * (if (g.portrait) 0.55f else 0.52f)
    /** Points sorted into depth x loudness groups, one draw call each. */
    private val buf = Array(DEPTHS * TONES) { FloatArray(n * 2) }
    private val cnt = IntArray(DEPTHS * TONES)
    private val paint = line(dp)
    private val shellAge = FloatArray(SHELLS) { 9f }; private val shellPush = FloatArray(SHELLS); private var shellAt = 0; private var beats = -1
    private val shell = FloatArray((n / SHELL_EVERY + 1) * 2)
    private val haze = fill(RadialGradient(0f, 0f, 1f, intArrayOf(ink.at(0.1f, 0.10f), ink.at(0.12f, 0.20f), ink.at(0.22f, 0.50f), ink.at(0.14f, 0.18f), ink.at(0.1f, 0f)), floatArrayOf(0f, 0.38f, 0.60f, 0.76f, 1f), Shader.TileMode.CLAMP))

    init {
        val golden = PI.toFloat() * (3f - sqrt(5f))
        for (i in 0 until n) {
            val y = 1f - 2f * (i + 0.5f) / n; val r = sqrt(1f - y * y); val a = golden * i
            ux[i] = cos(a) * r; uy[i] = y; uz[i] = sin(a) * r
            reads[i] = abs(y).pow(0.85f); lobe[i] = 0.70f + 0.30f * sin(3f * a + y * 4f)
        }
    }

    override fun step(m: VisualizerMix, dt: Float) {
        for (i in 0 until SHELLS) shellAge[i] += dt
        if (beats < 0) beats = m.beats
        if (m.beats != beats) { beats = m.beats; if (m.pulse > 0.45f) { shellAt = (shellAt + 1) % SHELLS; shellAge[shellAt] = 0f; shellPush[shellAt] = m.pulse } }
    }

    override fun prime(m: VisualizerMix) { beats = m.beats; if (m.awake > 0.5f) { shellAge[0] = 0.35f; shellPush[0] = 0.7f } }

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        c.save(); c.translate(cx, cy); val hr = radius * (1.5f + 0.25f * m.bass); c.scale(hr, hr)
        haze.alpha = alpha(strength * (if (g.dark) 0.5f + 0.3f * m.bass + 0.2f * m.pulse else 0.22f)); c.drawCircle(0f, 0f, 1f, haze); c.restore()
        val a = m.flow * 0.22f; val ca = cos(a); val sa = sin(a)
        val ct = cos(TILT); val st = sin(TILT); val cr = cos(ROLL); val sr = sin(ROLL)
        cnt.fill(0)
        for (i in 0 until n) {
            val v = m.at(reads[i]) * lobe[i]
            val r = radius * (0.92f + 0.62f * v * v + 0.05f * m.pulse)
            val x = ux[i] * ca + uz[i] * sa; val z = uz[i] * ca - ux[i] * sa
            val y = uy[i] * ct - z * st; val d = uy[i] * st + z * ct
            val persp = 1f + 0.16f * d
            val px = cx + (x * cr - y * sr) * r * persp; val py = cy + (x * sr + y * cr) * r * persp
            val depth = ((d + 1f) * 0.5f * DEPTHS).toInt().coerceIn(0, DEPTHS - 1); val tone = (v * 1.25f * TONES).toInt().coerceIn(0, TONES - 1)
            val k = depth * TONES + tone; val at = cnt[k]
            buf[k][at] = px; buf[k][at + 1] = py; cnt[k] = at + 2
        }
        val big = if (g.lite) 1.35f else 1f
        for (depth in 0 until DEPTHS) for (tone in 0 until TONES) {
            val k = depth * TONES + tone; if (cnt[k] == 0) continue
            val u = depth / (DEPTHS - 1f); val q = tone / (TONES - 1f)
            paint.strokeWidth = (0.9f + 1.9f * u + 1.7f * q * (0.4f + 0.6f * u)) * dp * big
            paint.color = ink.at(0.14f + 0.28f * u + 0.52f * q * (0.4f + 0.6f * u), strength * (0.16f + 0.62f * u * u + 0.20f * q))
            c.drawPoints(buf[k], 0, cnt[k], paint)
        }
        for (s in 0 until SHELLS) {
            val age = shellAge[s]; if (age > 1.4f) continue
            val u = age / 1.4f; val r = radius * (1.12f + 0.95f * (1f - (1f - u) * (1f - u)))
            var k = 0; var i = s
            while (i < n) {
                val x = ux[i] * ca + uz[i] * sa; val z = uz[i] * ca - ux[i] * sa; val y = uy[i] * ct - z * st
                shell[k] = cx + (x * cr - y * sr) * r; shell[k + 1] = cy + (x * sr + y * cr) * r; k += 2; i += SHELL_EVERY
            }
            paint.strokeWidth = 1.7f * dp * big; paint.color = ink.at(0.85f, strength * shellPush[s] * (1f - u) * (1f - u) * 0.8f)
            c.drawPoints(shell, 0, k, paint)
        }
    }

    private companion object { const val DEPTHS = 5; const val TONES = 4; const val SHELLS = 3; const val SHELL_EVERY = 7; const val TILT = 0.42f; const val ROLL = -0.36f }
}

// ------------------------------------------------------------------------------------------------ Groove

/** Groove: a record seen from close by. The needle writes the music at the inner turn, and it winds outward as new music arrives: quiet passages are smooth lines, loud ones rough. */
internal class GroovePainter(g: VisualizerCanvas) : MusicPainter(g) {
    private val turns = if (g.lite) 11 else 19
    private val steps = if (g.lite) 150 else 300
    private val total = turns * steps
    private val hist = FloatArray(total + 1)
    private var head = 0
    private var frac = 0f
    private var lastFlow = Float.NaN
    private var flip = 1f
    private val inner = g.short * 0.27f
    private val outer = hypot(w, h) * 0.86f
    private val cx = if (g.portrait) w * 0.86f else w * 0.80f
    private val cy = if (g.portrait) h * 0.74f else h * 0.86f
    private val buf = Array(TONES) { FloatArray(total * 4) }
    private val cnt = IntArray(TONES)
    private val paints = Array(TONES) { curve((0.75f + 0.28f * it) * dp) }
    private val cosT = FloatArray(steps) { cos(TAU * it / steps) }; private val sinT = FloatArray(steps) { sin(TAU * it / steps) }
    private val sheen = fill(SweepGradient(cx, cy, intArrayOf(ink.at(0.3f, 0f), ink.at(0.5f, 0.55f), ink.at(0.3f, 0f), ink.at(0.3f, 0f), ink.at(0.45f, 0.42f), ink.at(0.3f, 0f), ink.at(0.3f, 0f)), floatArrayOf(0.44f, 0.545f, 0.64f, 0.66f, 0.72f, 0.80f, 1f)))
    private val label = fill(RadialGradient(cx, cy, inner * 0.86f, intArrayOf(ink.at(0.55f, 0.8f), ink.at(0.25f, 0.75f), ink.at(0.12f, 0.65f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP), glow = false)
    private val thin = line(1.1f * dp); private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (g.dark) Color.BLACK else 0xFFF3F3F6.toInt() }

    override fun prime(m: VisualizerMix) {
        for (i in 0..total) {
            val s = i / 7f; val v = (0.30f + 0.30f * sin(s * 0.11f) + 0.22f * sin(s * 0.037f + 1f)).coerceAtLeast(0f) * (0.35f + 0.65f * abs(sin(s * 0.9f)))
            hist[i] = (if (i % 2 == 0) 1f else -1f) * v * (0.4f + m.level)
        }
        frac = 0f
    }

    override fun step(m: VisualizerMix, dt: Float) {
        if (lastFlow.isNaN()) lastFlow = m.flow
        frac += (m.flow - lastFlow).coerceIn(0f, 0.2f) * steps / 4.4f; lastFlow = m.flow
        while (frac >= 1f) {
            frac -= 1f; head = (head + 1) % hist.size; flip = -flip
            val grain = 0.72f + 0.28f * sin(head * 1.7f)
            hist[head] = flip * (0.75f * m.bass + 0.45f * m.mid + 0.5f * m.pulse).coerceIn(0f, 1f) * grain
        }
    }

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        sheen.alpha = alpha(strength * (if (g.dark) 0.62f + 0.3f * m.level else 0.3f)); c.drawCircle(cx, cy, outer, sheen)
        cnt.fill(0)
        val pitch = (outer - inner) / turns
        // The disc turns under a needle that stands still, at the upper left of the label.
        val turn = NEEDLE * steps
        var px = 0f; var py = 0f; var pa = 0f
        for (a in 0 until total) {
            val r = inner + (a + frac) / steps * pitch
            val angle = turn + a + frac
            val i0 = angle.toInt(); val f = angle - i0; val k0 = i0 % steps; val k1 = (i0 + 1) % steps
            val cc = cosT[k0] + (cosT[k1] - cosT[k0]) * f; val ss = sinT[k0] + (sinT[k1] - sinT[k0]) * f
            val v = hist[(head - a + hist.size * 2) % hist.size]
            val rr = r + v * pitch * 0.50f
            val x = cx + cc * rr; val y = cy + ss * rr
            if (a > 0 && (x > -40f && x < w + 40f && y > -40f && y < h + 40f)) {
                val loud = max(abs(v), pa)
                val t = (loud * 1.3f * TONES).toInt().coerceIn(0, TONES - 1); val at = cnt[t]; val b = buf[t]
                b[at] = px; b[at + 1] = py; b[at + 2] = x; b[at + 3] = y; cnt[t] = at + 4
            }
            px = x; py = y; pa = abs(v)
        }
        for (t in 0 until TONES) {
            if (cnt[t] == 0) continue
            val u = t / (TONES - 1f)
            paints[t].color = ink.at(0.24f + 0.46f * u, strength * (if (g.dark) 0.34f + 0.36f * u else 0.34f + 0.3f * u)); c.drawLines(buf[t], 0, cnt[t], paints[t])
        }
        val r = inner * 0.86f * (1f + 0.02f * m.pulse)
        c.drawCircle(cx, cy, r, hole)
        label.alpha = alpha(strength * (if (g.dark) 0.62f + 0.35f * m.pulse else 0.5f)); c.drawCircle(cx, cy, r, label)
        thin.color = ink.at(0.8f, strength * 0.5f); c.drawCircle(cx, cy, r * 0.93f, thin); c.drawCircle(cx, cy, r * 0.40f, thin)
        c.drawCircle(cx, cy, r * 0.075f, hole)
        val nx = cx + cos(TAU * NEEDLE) * (inner + 2f * dp); val ny = cy + sin(TAU * NEEDLE) * (inner + 2f * dp)
        thin.color = ink.at(1f, strength * m.awake * 0.9f); thin.style = Paint.Style.FILL; c.drawCircle(nx, ny, (2.2f + 3.2f * m.pulse) * dp, thin); thin.style = Paint.Style.STROKE
    }

    private companion object { const val TONES = 4; const val NEEDLE = 0.62f }
}

// ------------------------------------------------------------------------------------------------ Cells

/** Cells: one layer of plant tissue. Every cell has a note of its own, low by the heart and high at the rim, and the sound reaches the far cells a moment later. */
internal class CellsPainter(g: VisualizerCanvas) : MusicPainter(g) {
    private class Cell(val x: Float, val y: Float, val wall: Path, val body: Path, val band: Float, val delay: Int, val light: Paint, val nx: Float, val ny: Float, val r: Float, val tone: Float)

    private val hx = w * 0.5f; private val hy = h * (if (g.portrait) 0.70f else 0.72f)
    private val cells: List<Cell>
    /** The last readings, newest at [head]: a cell reads the one from its distance ago. */
    private val hist = Array(DELAYS) { FloatArray(32) }
    private var head = 0
    private var since = 0f
    private val wallPaint = line(1.1f * dp, glow = false)
    private val core = fill()

    init {
        val size = g.short / (if (g.lite) 3.6f else if (g.portrait) 4.6f else 4.2f)
        val sx = ArrayList<Float>(); val sy = ArrayList<Float>()
        val rnd = java.util.Random(11)
        var row = 0; var y = -size
        while (y < h + size) {
            var x = -size + (if (row % 2 == 0) 0f else size / 2f)
            while (x < w + size) { sx += x + (rnd.nextFloat() - 0.5f) * size * 0.62f; sy += y + (rnd.nextFloat() - 0.5f) * size * 0.55f; x += size }
            y += size * 0.88f; row++
        }
        val px = sx.toFloatArray(); val py = sy.toFloatArray()
        // Two rounds of moving each seed to the middle of its cell: even, full cells, like tissue.
        repeat(2) { for (i in px.indices) { val q = region(i, px, py, size); if (q.size >= 6) { val c = centre(q); px[i] = c[0]; py[i] = c[1] } } }
        val far = hypot(max(hx, w - hx), max(hy, h - hy))
        val tiles = arrayOf(dots(), hatch())
        val out = ArrayList<Cell>()
        for (i in px.indices) {
            val q = region(i, px, py, size); if (q.size < 6) continue
            val c = centre(q)
            if (c[0] < -size * 0.7f || c[0] > w + size * 0.7f || c[1] < -size * 0.7f || c[1] > h + size * 0.7f) continue
            val d = (hypot(c[0] - hx, c[1] - hy) / far).coerceIn(0f, 1f)
            val r = reach(q, c)
            val tone = 0.12f + 0.38f * (1f - d) + 0.16f * rnd.nextFloat()
            val glow = RadialGradient(0f, r * 0.18f, r * 1.05f, intArrayOf(ink.at(tone + 0.20f), ink.at(tone, 0.74f), ink.at(tone - 0.12f, 0.24f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            val kind = i % 5
            val sh: Shader = if (kind < 2) ComposeShader(glow, BitmapShader(tiles[kind], Shader.TileMode.REPEAT, Shader.TileMode.REPEAT), PorterDuff.Mode.DST_IN) else glow
            out += Cell(c[0], c[1], rounded(q, c, 0.955f), rounded(q, c, 0.86f), (d * 0.92f + 0.08f * rnd.nextFloat()), (d * (DELAYS - 1)).toInt(), fill(sh, glow = false),
                (rnd.nextFloat() - 0.5f) * r * 0.5f, (rnd.nextFloat() - 0.5f) * r * 0.5f, r, tone)
        }
        cells = out
    }

    /** The cell of seed [i]: a box cut down by the line halfway to every other seed. */
    private fun region(i: Int, px: FloatArray, py: FloatArray, size: Float): FloatArray {
        val s = size * 1.6f
        var poly = floatArrayOf(px[i] - s, py[i] - s, px[i] + s, py[i] - s, px[i] + s, py[i] + s, px[i] - s, py[i] + s)
        for (j in px.indices) {
            if (j == i) continue
            val dx = px[j] - px[i]; val dy = py[j] - py[i]
            if (dx * dx + dy * dy > 10f * size * size) continue
            val mx = (px[i] + px[j]) / 2f; val my = (py[i] + py[j]) / 2f
            val out = ArrayList<Float>(poly.size + 4)
            var k = 0
            while (k < poly.size) {
                val ax = poly[k]; val ay = poly[k + 1]; val n = (k + 2) % poly.size; val bx = poly[n]; val by = poly[n + 1]
                val da = (ax - mx) * dx + (ay - my) * dy; val db = (bx - mx) * dx + (by - my) * dy
                if (da <= 0f) { out += ax; out += ay }
                if ((da < 0f && db > 0f) || (da > 0f && db < 0f)) { val t = da / (da - db); out += ax + (bx - ax) * t; out += ay + (by - ay) * t }
                k += 2
            }
            poly = out.toFloatArray()
            if (poly.size < 6) break
        }
        return poly
    }

    private fun centre(q: FloatArray): FloatArray {
        var a = 0f; var x = 0f; var y = 0f; var k = 0
        while (k < q.size) { val n = (k + 2) % q.size; val cr = q[k] * q[n + 1] - q[n] * q[k + 1]; a += cr; x += (q[k] + q[n]) * cr; y += (q[k + 1] + q[n + 1]) * cr; k += 2 }
        return if (abs(a) < 1e-3f) floatArrayOf(q[0], q[1]) else floatArrayOf(x / (3f * a), y / (3f * a))
    }

    private fun reach(q: FloatArray, c: FloatArray): Float { var m = 0f; var k = 0; while (k < q.size) { m = max(m, hypot(q[k] - c[0], q[k + 1] - c[1])); k += 2 }; return m }

    /** The polygon round its own middle, a little smaller, with every corner turned into a curve. */
    private fun rounded(q: FloatArray, c: FloatArray, scale: Float): Path {
        val n = q.size / 2; val p = Path()
        fun x(i: Int) = (q[(i % n) * 2] - c[0]) * scale
        fun y(i: Int) = (q[(i % n) * 2 + 1] - c[1]) * scale
        for (i in 0 until n) {
            // Leave each side at 30 percent and 70 percent of its length; the corner between is one curve.
            val ax = x(i) + (x(i + 1) - x(i)) * 0.70f; val ay = y(i) + (y(i + 1) - y(i)) * 0.70f
            val bx = x(i + 1) + (x(i + 2) - x(i + 1)) * 0.30f; val by = y(i + 1) + (y(i + 2) - y(i + 1)) * 0.30f
            if (i == 0) p.moveTo(ax, ay) else p.lineTo(ax, ay)
            p.quadTo(x(i + 1), y(i + 1), bx, by)
        }
        p.close()
        return p
    }

    private fun dots(): Bitmap {
        val s = (6f * dp).toInt().coerceAtLeast(3)
        return Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { b -> val c = Canvas(b); c.drawColor(0x2EFFFFFF); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }; c.drawCircle(s / 2f, s / 2f, s * 0.27f, p) }
    }

    private fun hatch(): Bitmap {
        val s = (6f * dp).toInt().coerceAtLeast(3); val f = s.toFloat()
        return Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); c.drawColor(0x2EFFFFFF); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = f * 0.26f }
            for (k in -1..1) c.drawLine(k * f - f * 0.2f, f * 1.2f, k * f + f * 1.2f, -f * 0.2f, p)
        }
    }

    override fun prime(m: VisualizerMix) { for (k in hist.indices) { val a = 0.45f + 0.55f * abs(cos(k * 0.62f)); for (b in 0 until 32) hist[(DELAYS - k) % DELAYS][b] = (m.bands[b] * a * 1.15f).coerceAtMost(1f) }; head = 0 }

    override fun step(m: VisualizerMix, dt: Float) {
        since += dt
        while (since >= TICK) { since -= TICK; head = (head + 1) % DELAYS; m.bands.copyInto(hist[head]) }
    }

    override fun draw(c: Canvas, m: VisualizerMix, strength: Float) {
        for (q in cells) {
            val row = hist[(head - q.delay + DELAYS) % DELAYS]
            val x = q.band * 31f; val i = x.toInt().coerceAtMost(30); val v = row[i] + (row[i + 1] - row[i]) * (x - i)
            c.save(); c.translate(q.x, q.y)
            wallPaint.color = ink.at(q.tone + 0.2f, strength * (if (g.dark) 0.20f + 0.25f * v else 0.30f)); c.drawPath(q.wall, wallPaint)
            val s = 0.86f + 0.14f * v
            c.scale(s, s)
            q.light.alpha = alpha(strength * (if (g.dark) 0.13f + 0.80f * v * v else 0.16f + 0.5f * v)); c.drawPath(q.body, q.light)
            core.color = ink.at(q.tone + 0.30f, strength * (0.24f + 0.46f * v)); c.drawCircle(q.nx, q.ny, q.r * (0.055f + 0.075f * v), core)
            c.restore()
        }
    }

    private companion object { const val DELAYS = 14; const val TICK = 0.035f }
}

/** The leading colour of an album cover: the most common strong hue in a small copy of it; null when it has none (a black and white cover, or no cover). Off the main thread. */
internal object CoverColour {
    fun of(cover: Bitmap): Int? {
        val s = 24
        val small = runCatching { Bitmap.createScaledBitmap(cover, s, s, true).let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it } }.getOrNull() ?: return null
        val px = IntArray(s * s); small.getPixels(px, 0, s, 0, 0, s, s)
        return leading(px)
    }

    /** Pure: the strongest of 18 hue groups, weighted by how vivid each pixel is, brought to a brightness that shows on black. */
    fun leading(px: IntArray): Int? {
        val weight = FloatArray(18); val hs = FloatArray(18); val ss = FloatArray(18)
        val hsv = FloatArray(3)
        for (p in px) {
            Color.colorToHSV(p, hsv)
            val k = hsv[1] * hsv[1] * hsv[2]; if (hsv[1] < 0.18f || hsv[2] < 0.12f) continue
            val b = (hsv[0] / 20f).toInt().coerceIn(0, 17)
            weight[b] += k; hs[b] += hsv[0] * k; ss[b] += hsv[1] * k
        }
        val b = weight.indices.maxByOrNull { weight[it] } ?: return null
        if (weight[b] < px.size * 0.01f) return null
        return Color.HSVToColor(floatArrayOf(hs[b] / weight[b], (ss[b] / weight[b]).coerceIn(0.35f, 0.80f), 0.92f))
    }
}
