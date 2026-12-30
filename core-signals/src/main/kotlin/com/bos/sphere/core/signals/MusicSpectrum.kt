package com.bos.sphere.core.signals

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One reading of the music: how strong each of [BANDS] pitches is (low to high, 0..1), the wave itself (-1..1) and whether a beat landed. Reused, never reallocated. */
class MusicFrame {
    val bands = FloatArray(BANDS)
    val wave = FloatArray(WAVE)
    /** 0..1: how loud the whole of it is. */
    var level = 0f
    /** 0..1: how hard a beat landed in this reading; 0 when none did. */
    var beat = 0f

    fun clear() { bands.fill(0f); wave.fill(0f); level = 0f; beat = 0f }
    fun copyFrom(o: MusicFrame) { o.bands.copyInto(bands); o.wave.copyInto(wave); level = o.level; beat = o.beat }

    companion object {
        const val BANDS = 32
        const val WAVE = 128
    }
}

/**
 * Turns the short piece of sound Android hands over (1,024 eight-bit samples, mono) into a [MusicFrame]. Pure: no Android, no allocation per reading. The platform's own
 * transform is eight-bit too and loses the quiet high notes, so this does its own on the wave.
 */
class MusicSpectrum(private val size: Int = 1024) {
    init { require(size >= 64 && size and (size - 1) == 0) { "size must be a power of two" } }

    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2.0 * PI * it / (size - 1))).toFloat() }
    private val cosT = FloatArray(size / 2) { cos(2.0 * PI * it / size).toFloat() }
    private val sinT = FloatArray(size / 2) { sin(2.0 * PI * it / size).toFloat() }
    private val mag = FloatArray(size / 2)
    private val prev = FloatArray(MusicFrame.BANDS)
    /** The loudest a band has been lately, falling slowly: a quiet song fills the picture as a loud one does. */
    private var ceiling = START_CEILING
    private var fluxMean = 0f
    private var sinceBeat = 1f

    /** Reads [samples] (unsigned bytes, 128 = silence, as Android's Visualizer gives them) into [out]. [dt] is the time in seconds since the last reading. */
    fun read(samples: ByteArray, sampleRateHz: Int, dt: Float, out: MusicFrame) {
        val n = minOf(size, samples.size)
        var mean = 0f
        for (i in 0 until n) mean += (samples[i].toInt() and 0xFF) - 128
        mean /= n.coerceAtLeast(1)
        var peak = 0f
        for (i in 0 until size) {
            val v = if (i < n) ((samples[i].toInt() and 0xFF) - 128 - mean) / 128f else 0f
            peak = max(peak, abs(v))
            re[i] = v * window[i]; im[i] = 0f
        }
        for (i in 0 until MusicFrame.WAVE) {
            val at = i * (n - 1) / (MusicFrame.WAVE - 1)
            out.wave[i] = if (n > 1) ((samples[at].toInt() and 0xFF) - 128 - mean) / 128f else 0f
        }
        sinceBeat += dt
        if (peak < SILENCE) {
            for (i in out.bands.indices) { out.bands[i] = 0f; prev[i] = 0f }
            out.wave.fill(0f); out.level = 0f; out.beat = 0f; fluxMean = 0f
            return
        }
        transform()
        for (i in mag.indices) mag[i] = sqrt(re[i] * re[i] + im[i] * im[i]) * 4f / size
        var top = 0f; var sum = 0f; var flux = 0f
        val hzPerBin = sampleRateHz.toFloat() / size
        for (b in 0 until MusicFrame.BANDS) {
            val lo = edgeHz(b) / hzPerBin; val hi = edgeHz(b + 1) / hzPerBin
            // High notes carry far less energy than low ones in almost all music: lift them so that they show.
            val lift = LIFT_DB_PER_OCTAVE * ln(edgeHz(b) / LOW_HZ) / LN2
            val db = 20f * log10(strongest(lo, hi) + 1e-6f) + lift
            val v = ((db + FLOOR_DB) / FLOOR_DB).coerceIn(0f, 1.4f)
            out.bands[b] = v
            top = max(top, v)
        }
        ceiling = if (top > ceiling) ceiling + (top - ceiling) * (1f - exp(-dt / 0.15f)) else ceiling + (max(top, MIN_CEILING) - ceiling) * (1f - exp(-dt / 6f))
        for (b in 0 until MusicFrame.BANDS) {
            // The curve opens the gap between what leads and what fills in.
            val v = (out.bands[b] / ceiling).coerceIn(0f, 1f).pow(CURVE)
            out.bands[b] = v
            sum += v
            if (b < BEAT_BANDS) flux += max(0f, v - prev[b])
            prev[b] = v
        }
        out.level = (sum / MusicFrame.BANDS * 1.8f).coerceIn(0f, 1f)
        flux /= BEAT_BANDS
        val hit = flux > fluxMean * 1.7f + 0.05f && sinceBeat > BEAT_GAP_S
        out.beat = if (hit) ((flux - fluxMean) * 3.2f).coerceIn(0.35f, 1f) else 0f
        if (hit) sinceBeat = 0f
        fluxMean += (flux - fluxMean) * (1f - exp(-dt / 1.2f))
    }

    /** The strongest value between two fractional bins; a range narrower than a bin is read between its neighbours, so the lowest bands do not repeat one bin. */
    private fun strongest(lo: Float, hi: Float): Float {
        val a = floor(lo).toInt(); val b = floor(hi).toInt()
        if (b - a < 1) return between((lo + hi) / 2f)
        var m = max(between(lo), between(hi))
        for (i in (a + 1)..minOf(b, mag.size - 1)) m = max(m, mag[i])
        return m
    }

    private fun between(x: Float): Float {
        val i = floor(x).toInt().coerceIn(0, mag.size - 1); val j = minOf(i + 1, mag.size - 1)
        val f = (x - i).coerceIn(0f, 1f)
        return mag[i] * (1f - f) + mag[j] * f
    }

    /** In-place radix-2 transform. */
    private fun transform() {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) { val r = re[i]; re[i] = re[j]; re[j] = r; val m = im[i]; im[i] = im[j]; im[j] = m }
        }
        var len = 2
        while (len <= size) {
            val half = len / 2; val step = size / len
            var i = 0
            while (i < size) {
                for (k in 0 until half) {
                    val c = cosT[k * step]; val s = -sinT[k * step]
                    val p = i + k; val q = p + half
                    val tr = re[q] * c - im[q] * s; val ti = re[q] * s + im[q] * c
                    re[q] = re[p] - tr; im[q] = im[p] - ti
                    re[p] += tr; im[p] += ti
                }
                i += len
            }
            len = len shl 1
        }
    }

    companion object {
        const val LOW_HZ = 45f
        const val HIGH_HZ = 13_000f
        private const val LIFT_DB_PER_OCTAVE = 3.2f
        private const val FLOOR_DB = 58f
        private const val CURVE = 2.2f
        private const val MIN_CEILING = 0.45f
        private const val START_CEILING = 0.8f
        /** Two steps of an eight-bit sample: below it there is no music, only rounding. */
        private const val SILENCE = 2.5f / 128f
        private const val BEAT_BANDS = 7
        private const val BEAT_GAP_S = 0.34f
        private val LN2 = ln(2f)

        /** The lower edge of band [b]: evenly spread in pitch between [LOW_HZ] and [HIGH_HZ]. */
        fun edgeHz(b: Int): Float = LOW_HZ * (HIGH_HZ / LOW_HZ).pow(b / MusicFrame.BANDS.toFloat())
    }
}

/**
 * Movement for a phone that is playing music Liftoff may not hear (no permission, or the sound is out of reach): a steady pulse and slow swells whose tempo and shape
 * come from [seed], the track's name, so one song always looks the same and two songs differ. It follows playback, not the sound, and is kept quieter than the real
 * thing. Pure and deterministic.
 */
class GuidedMusic(seed: Int) {
    private val r = java.util.Random(seed.toLong() * 7919L + 17L)
    val bpm: Float = 84f + r.nextInt(12) * 4f
    private val phase = FloatArray(MusicFrame.BANDS) { r.nextFloat() * 6.283f }
    private val pace = FloatArray(MusicFrame.BANDS) { 0.25f + r.nextFloat() * 0.6f }
    private val lean = 0.25f + r.nextFloat() * 0.5f
    private var lastBeat = -1L

    /** The picture at [t] seconds. */
    fun read(t: Float, out: MusicFrame) {
        val beats = t * bpm / 60f
        val n = floor(beats).toLong()
        val into = beats - n
        val kick = exp(-into * 5f)
        val off = exp(-((into + 0.5f) % 1f) * 7f)
        val swell = 0.65f + 0.35f * sin(beats * 2f * PI.toFloat() / 32f)
        var sum = 0f
        for (b in 0 until MusicFrame.BANDS) {
            val x = b / (MusicFrame.BANDS - 1f)
            val low = exp(-x * x * 26f) * kick
            val high = exp(-(1f - x) * (1f - x) * 12f) * off * 0.5f
            val body = exp(-(x - lean) * (x - lean) * 9f) * (0.45f + 0.35f * sin(t * pace[b] * 2.4f + phase[b]))
            out.bands[b] = ((low * 0.85f + high + body) * swell * LEVEL).coerceIn(0f, 1f)
            sum += out.bands[b]
        }
        for (i in 0 until MusicFrame.WAVE) {
            val u = i / (MusicFrame.WAVE - 1f)
            out.wave[i] = LEVEL * (0.45f * sin(u * 12.6f + t * 3.1f) * kick + 0.25f * sin(u * 31f - t * 4.3f + phase[0])) * swell
        }
        out.level = (sum / MusicFrame.BANDS * 1.8f).coerceIn(0f, 1f)
        out.beat = if (n != lastBeat) (if (n % 4L == 0L) 0.7f else 0.45f) else 0f
        lastBeat = n
    }

    companion object { const val LEVEL = 0.72f }
}

/** What a visualizer is moved by right now. */
enum class MusicState {
    /** Nothing is playing: it settles and then costs nothing. */
    Quiet,
    /** Something is playing and Liftoff hears it. */
    Heard,
    /** Something is playing that Liftoff cannot hear: [GuidedMusic]. */
    Guided,
}

/**
 * The eased picture a painter draws from. Readings come 15 to 30 times a second and jump; this follows them quickly up and slowly down, keeps the beat ringing for a moment, and runs a
 * clock ([flow]) that hurries with the music and stops when it stops. One instance per wallpaper on screen, stepped once per drawn frame.
 */
class VisualizerMix {
    val bands = FloatArray(MusicFrame.BANDS)
    val wave = FloatArray(MusicFrame.WAVE)
    /** 0..1, the low, middle and high thirds. */
    var bass = 0f; private set
    var mid = 0f; private set
    var treble = 0f; private set
    var level = 0f; private set
    /** 1 as a beat lands, falling to 0 within half a second. */
    var pulse = 0f; private set
    /** Seconds of movement: runs at about 1 with music, faster when loud, and stops at rest. */
    var flow = 0f; private set
    /** 0 = at rest, 1 = music (or an outside level) is moving it. Eases over about two seconds, so nothing starts or stops with a jerk. */
    var awake = 0f; private set
    /** 0.35..1: light and movement as scaled by the outside level; 1 when nobody drives. */
    var drive = 1f; private set
    /** Counts beats, for painters that do something new on each. */
    var beats = 0; private set

    /** True when it has come to rest: the picture will not change until something plays, so drawing can stop. */
    val settled: Boolean get() = awake < 0.004f && pulse < 0.01f

    /** Moves on by [dt] seconds. [input] null = nothing playing; [outside] is [WallpaperDrive.level]. */
    fun step(input: MusicFrame?, outside: Float?, dt: Float) {
        val moving = input != null || outside != null
        awake = toward(awake, if (moving) 1f else 0f, dt, if (moving) 0.5f else 1.3f)
        if (!moving && awake < 0.004f) awake = 0f
        drive = toward(drive, if (outside == null) 1f else 0.35f + 0.65f * outside, dt, 0.8f)
        for (b in bands.indices) {
            val target = when {
                input != null -> input.bands[b] * drive
                // An outside level alone: slow swells, higher and wider with the level.
                outside != null -> outside * (0.30f + 0.22f * sin(flow * 0.9f + b * 0.55f) + 0.14f * sin(flow * 0.37f - b * 0.23f))
                else -> 0f
            }
            val v = bands[b]
            bands[b] = toward(v, target.coerceIn(0f, 1f), dt, if (target > v) ATTACK_S else RELEASE_S)
        }
        for (i in wave.indices) wave[i] = toward(wave[i], if (input != null) input.wave[i] * drive else 0f, dt, if (input != null) 0.05f else 0.4f)
        bass = mean(0, 8); mid = mean(8, 20); treble = mean(20, 32)
        level = toward(level, if (input != null) input.level * drive else if (outside != null) outside * 0.5f else 0f, dt, if (moving) 0.18f else 0.6f)
        pulse *= exp(-dt / 0.16f)
        if (input != null && input.beat > 0f) { val p = input.beat * drive; if (p > pulse) { pulse = p; beats++ } }
        flow += dt * awake * (0.45f + 0.9f * level + 0.25f * pulse) * (if (outside != null) 0.5f + 0.7f * outside else 1f)
    }

    private fun mean(a: Int, b: Int): Float { var s = 0f; for (i in a until b) s += bands[i]; return s / (b - a) }

    /** The band at [u] 0..1 of the way from low to high, read between neighbours. */
    fun at(u: Float): Float {
        val x = u.coerceIn(0f, 1f) * (bands.size - 1); val i = x.toInt().coerceAtMost(bands.size - 2); val f = x - i
        return bands[i] * (1f - f) + bands[i + 1] * f
    }

    /** One fixed, pleasant moment: what a thumbnail, the settings backdrop and reduced motion show. The same picture every time. */
    fun pose(amount: Float = 0.8f, at: Float = 41.3f) {
        val g = GuidedMusic(5); val f = MusicFrame()
        g.read(9.02f, f)
        for (b in bands.indices) bands[b] = (0.25f * f.bands[b] + amount * (0.38f + 0.3f * sin(b * 0.9f) * cos(b * 0.31f + 1f) + 0.28f * exp(-b * b / 30f))).coerceIn(0f, 1f)
        f.wave.copyInto(wave)
        bass = mean(0, 8); mid = mean(8, 20); treble = mean(20, 32)
        level = 0.5f * amount; pulse = 0.35f * amount; awake = 1f; drive = 1f; flow = at; beats = 3
    }

    private fun toward(v: Float, target: Float, dt: Float, seconds: Float): Float = v + (target - v) * (1f - exp(-dt / seconds))

    private companion object { const val ATTACK_S = 0.035f; const val RELEASE_S = 0.20f }
}
