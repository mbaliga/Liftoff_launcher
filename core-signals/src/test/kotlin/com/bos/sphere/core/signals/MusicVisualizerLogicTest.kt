package com.bos.sphere.core.signals

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The pure half of the Music visualizers (docs/decisions/musicVisualizers.md): reading a piece of sound, easing it, coming to rest, and the outside level. */
class MusicVisualizerLogicTest {
    private val rate = 44_100
    private val dt = 1f / 30f

    private fun tone(hz: Double, size: Double = 100.0) = ByteArray(1024) { (128 + size * sin(2 * PI * hz * it / rate)).toInt().toByte() }
    private val silence = ByteArray(1024) { 128.toByte() }
    private fun loudest(f: MusicFrame) = f.bands.indices.maxByOrNull { f.bands[it] }!!
    private fun read(s: MusicSpectrum, b: ByteArray, out: MusicFrame, times: Int = 8) = repeat(times) { s.read(b, rate, dt, out) }

    @Test fun aToneLightsTheBandItBelongsTo() {
        for (hz in listOf(80.0, 220.0, 440.0, 1000.0, 3000.0, 8000.0)) {
            val f = MusicFrame(); read(MusicSpectrum(), tone(hz), f)
            val b = loudest(f)
            assertTrue("$hz Hz landed in band $b: ${MusicSpectrum.edgeHz(b)}..${MusicSpectrum.edgeHz(b + 1)}", hz in MusicSpectrum.edgeHz(b) * 0.80..MusicSpectrum.edgeHz(b + 1) * 1.25)
            assertTrue("it is strong", f.bands[b] > 0.8f)
        }
    }

    @Test fun silenceAndRoundingNoiseAreNothing() {
        val f = MusicFrame(); val s = MusicSpectrum()
        read(s, silence, f); assertEquals(0f, f.level, 0f); assertTrue(f.bands.all { it == 0f })
        read(s, ByteArray(1024) { (128 + it % 2).toByte() }, f); assertEquals("one step of an eight-bit sample is rounding, not music", 0f, f.level, 0f)
    }

    @Test fun aQuietSongFillsThePictureAsALoudOneDoes() {
        val loud = MusicFrame(); val quiet = MusicFrame()
        read(MusicSpectrum(), tone(440.0, 110.0), loud, 200); read(MusicSpectrum(), tone(440.0, 14.0), quiet, 200)
        assertTrue("quiet ${quiet.bands.max()} loud ${loud.bands.max()}", quiet.bands.max() > 0.75f * loud.bands.max())
    }

    @Test fun beatsAreFoundOnceEachAndASteadyToneHasNone() {
        val s = MusicSpectrum(); val f = MusicFrame(); var beats = 0
        for (i in 0 until 150) { s.read(if (i % 15 < 3) tone(70.0, 110.0) else tone(900.0, 12.0), rate, dt, f); if (f.beat > 0f) beats++ }
        assertTrue("ten kicks in five seconds, found $beats", beats in 8..11)
        val steady = MusicSpectrum(); beats = 0
        for (i in 0 until 150) { steady.read(tone(70.0), rate, dt, f); if (i > 5 && f.beat > 0f) beats++ }
        assertEquals(0, beats)
    }

    @Test fun itMovesUpQuicklyDownSlowlyAndComesToRest() {
        val m = VisualizerMix(); val f = MusicFrame().also { it.bands.fill(1f); it.level = 1f }
        assertTrue("it starts at rest", m.settled)
        repeat(4) { m.step(f, null, dt) }
        assertTrue("four frames up: ${m.bands[0]}", m.bands[0] > 0.9f)
        repeat(4) { m.step(null, null, dt) }
        assertTrue("four frames down, still falling: ${m.bands[0]}", m.bands[0] in 0.3f..0.7f)
        var frames = 0
        while (!m.settled && frames < 600) { m.step(null, null, dt); frames++ }
        assertTrue("at rest after $frames frames", frames * dt in 2f..9f)
        val flow = m.flow; repeat(30) { m.step(null, null, dt) }
        assertEquals("nothing moves at rest, so nothing needs drawing", flow, m.flow, 0f)
    }

    @Test fun anOutsideLevelScalesMusicAndMovesTheWallpaperAlone() {
        val f = MusicFrame().also { it.bands.fill(1f); it.level = 1f }
        val calm = VisualizerMix(); val free = VisualizerMix(); val alone = VisualizerMix()
        repeat(150) { calm.step(f, 0f, dt); free.step(f, null, dt); alone.step(null, 0.8f, dt) }
        assertTrue("calm ${calm.bands[5]} free ${free.bands[5]}", calm.bands[5] < free.bands[5] * 0.5f)
        assertTrue("and slower", calm.flow < free.flow * 0.7f)
        assertTrue("with no music it still moves", alone.level > 0.2f && alone.flow > 0.5f && !alone.settled)
    }

    @Test fun aSongAlwaysLooksTheSameAndTwoSongsDiffer() {
        fun at(seed: Int) = MusicFrame().also { GuidedMusic(seed).read(12.3f, it) }.bands.toList()
        assertEquals(at(7), at(7)); assertTrue(at(7) != at(8))
        val f = MusicFrame(); val g = GuidedMusic(3); var peak = 0f; var beats = 0
        for (i in 0 until 600) { g.read(i * dt, f); peak = maxOf(peak, f.bands.max()); if (f.beat > 0f) beats++ }
        assertTrue("kept quieter than the real thing: $peak", peak in 0.3f..1f)
        assertEquals("its beats keep its tempo", g.bpm * 20f / 60f, beats.toFloat(), 1.5f)
    }

    @Test fun theStillPictureIsTheSameEveryTime() {
        val a = VisualizerMix().also { it.pose() }; val b = VisualizerMix().also { it.pose() }
        assertEquals(a.bands.toList(), b.bands.toList()); assertEquals(a.flow, b.flow, 0f)
        assertTrue(a.bands.all { it in 0f..1f } && a.bands.max() > 0.5f && abs(a.bands.min() - a.bands.max()) > 0.3f)
    }

    // -------------------------------------------------------------------------------- WallpaperDrive

    private var now = 0L
    @Before fun clock() { WallpaperDrive.resetForTest(); WallpaperDrive.clock = { now } }
    @After fun back() { WallpaperDrive.resetForTest(); WallpaperDrive.clock = { android.os.SystemClock.elapsedRealtime() } }

    @Test fun theNewestLevelWinsAndAStaleOneIsIgnored() {
        assertNull(WallpaperDrive.level())
        var woken = 0; val l: () -> Unit = { woken++ }; WallpaperDrive.addListener(l)
        now = 1_000; WallpaperDrive.publish("a", 0.4f); now = 2_000; WallpaperDrive.publish("b", 1.7f)
        assertEquals("kept inside 0..1", 1f, WallpaperDrive.level()!!, 0f); assertEquals(2, woken)
        WallpaperDrive.clear("b"); assertEquals(0.4f, WallpaperDrive.level()!!, 0f)
        now = 1_000 + WallpaperDrive.STALE_MS + 1; assertNull("a publisher that died leaves nothing behind", WallpaperDrive.level())
        WallpaperDrive.publish("a", Float.NaN); assertNull(WallpaperDrive.level())
        WallpaperDrive.removeListener(l); WallpaperDrive.publish("a", 0.1f); assertEquals(2, woken)
        assertFalse(WallpaperDrive.level()!! > 0.2f)
    }
}
