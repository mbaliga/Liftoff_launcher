package com.bos.sphere.feature.grid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.bos.sphere.core.data.LauncherPrefs
import com.bos.sphere.core.data.RadarIntensity
import com.bos.sphere.core.data.VisualizerColours
import com.bos.sphere.core.data.VisualizerSpec
import com.bos.sphere.core.data.VisualizerStyle
import com.bos.sphere.core.data.Wallpaper
import com.bos.sphere.core.data.WallpaperKind
import com.bos.sphere.core.data.WallpaperSurface
import com.bos.sphere.core.data.withWallpaper
import com.bos.sphere.core.design.GrantHooks
import com.bos.sphere.core.design.GrantKind
import com.bos.sphere.core.design.HyleColors
import com.bos.sphere.core.design.ReducedMotionTesting
import com.bos.sphere.core.quality.HomeLegibility
import com.bos.sphere.core.quality.MotionPrefs
import com.bos.sphere.core.signals.MusicFrame
import com.bos.sphere.core.signals.MusicSource
import com.bos.sphere.core.signals.MusicState
import com.bos.sphere.core.signals.VisualizerMix
import com.bos.sphere.core.signals.WallpaperDrive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A source whose music the test switches; counts what the wallpaper asked of it. */
private class FakeMusic : MusicSource {
    override var state = MusicState.Quiet
        private set
    var starts = 0; var stops = 0; var heard: Boolean? = null; var reads = 0
    private var changed: () -> Unit = {}
    override fun start(hear: Boolean, onChange: () -> Unit) { starts++; heard = hear; changed = onChange }
    override fun stop() { stops++ }
    override fun latest(out: MusicFrame) { reads++; out.bands.fill(0.8f); out.level = 0.8f; out.beat = 0f }
    fun play(s: MusicState) { state = s; changed() }
}

/**
 * The Music visualizers drawn for real (Robolectric native graphics) and their life on screen: they listen only while they may and must, come to rest, wake up, and are one still
 * picture under reduced motion. Pictures: `build/screenshots/music-*.png`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp-port-mdpi")
class MusicVisualizerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
    @After fun reset() { ReducedMotionTesting.force(null); GrantHooks.interceptor = null; WallpaperDrive.resetForTest() }

    private fun ink(c: VisualizerColours = VisualizerColours.Accent, dark: Boolean = true) = VisualizerInk.of(c, 0xFF8E7BFF.toInt(), null, dark)
    private fun paint(style: VisualizerStyle, w: Int, h: Int, dark: Boolean = true, lite: Boolean = false, dp: Float = 1f, set: (VisualizerMix, MusicPainter) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(if (dark) 0xFF000000.toInt() else 0xFFF3F3F6.toInt())
        val m = VisualizerMix(); val p = MusicPainter.of(style, VisualizerCanvas(w.toFloat(), h.toFloat(), dp, ink(dark = dark), lite))
        set(m, p); p.draw(c, m, 1f); return b
    }
    private fun light(b: Bitmap): Double { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); return px.sumOf { ((it shr 16) and 255) + ((it shr 8) and 255) + (it and 255) } / 765.0 / px.size }
    private fun same(a: Bitmap, b: Bitmap) = a.sameAs(b)
    private fun save(b: Bitmap, name: String) = File(outDir, "music-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun everyVisualizerDrawsAtRestAndMoreWithMusicInBothOrientations() {
        for (s in VisualizerStyle.entries) for ((w, h) in listOf(411 to 891, 891 to 411)) {
            val rest = paint(s, w, h) { m, p -> p.prime(m) }
            val loud = paint(s, w, h) { m, p -> m.pose(1f); p.prime(m) }
            save(rest, "${s.id}-${w}x$h-rest"); save(loud, "${s.id}-${w}x$h-loud")
            assertTrue("$s at rest is quiet, not empty: ${light(rest)}", light(rest) > 0.0008)
            assertTrue("$s with music is brighter: ${light(rest)} -> ${light(loud)}", light(loud) > light(rest) * 1.15)
            assertTrue("$s leaves most of the screen dark: ${light(loud)}", light(loud) < 0.30)
        }
    }

    @Test fun theLighterAndTheLightThemeVersionsDrawToo() {
        for (s in VisualizerStyle.entries) {
            val full = paint(s, 411, 891) { m, p -> m.pose(); p.prime(m) }
            val lite = paint(s, 411, 891, lite = true) { m, p -> m.pose(); p.prime(m) }
            assertFalse("$s has a lighter version", same(full, lite)); assertTrue(light(lite) > 0.002)
            val day = paint(s, 411, 891, dark = false) { m, p -> m.pose(); p.prime(m) }
            save(day, "${s.id}-day"); assertTrue("$s darkens a light surface: ${light(day)}", light(day) in 0.55..0.952)
        }
    }

    @Test fun stepsMoveThePictureAndTheSameStepsGiveTheSamePicture() {
        for (s in VisualizerStyle.entries) {
            fun run(n: Int) = paint(s, 411, 891) { m, p -> val f = MusicFrame(); val g = com.bos.sphere.core.signals.GuidedMusic(4); p.prime(m); for (i in 0 until n) { g.read(i / 30f, f); m.step(f, null, 1f / 30f); p.step(m, 1f / 30f) } }
            assertFalse("$s moves", same(run(60), run(75))); assertTrue("$s repeats", same(run(60), run(60)))
        }
    }

    @Test fun NFR_15_textReachesAaOverEveryVisualizerWithoutHidingIt() {
        val texts = listOf(0xFFE7E9F0.toInt(), 0xFFC9CDD6.toInt())
        for (s in VisualizerStyle.entries) for (c in VisualizerColours.entries) {
            val plan = HomeLegibility.plan(texts, VisualizerSamples.colors(VisualizerSpec(s, c), ink(c), RadarIntensity.Normal))
            assertTrue("$s $c reaches AA: $plan", plan.reachesAa && !plan.strengthened); assertTrue("$s $c stays visible under the scrim: $plan", plan.alpha <= 0.5)
        }
    }

    @Test fun theCoverGivesItsLeadingColourAndAGreyOneGivesNone() {
        val px = IntArray(576) { if (it % 3 == 0) 0xFFCC2020.toInt() else if (it % 3 == 1) 0xFF101010.toInt() else 0xFFEEEEEE.toInt() }
        val c = CoverColour.leading(px)!!; assertTrue("red leads: ${Integer.toHexString(c)}", ((c shr 16) and 255) > 200 && ((c shr 8) and 255) < 120)
        assertEquals(null, CoverColour.leading(IntArray(576) { val v = it % 256; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }))
    }

    // -------------------------------------------------------------------------------- its life on screen

    private val music = FakeMusic()
    private var hear by mutableStateOf(false)
    private var animate by mutableStateOf(true)
    private fun show() = rule.setContent { CompositionLocalProvider(LocalMusicSource provides { music }, LocalBatterySaverOverride provides false) { MusicVisualizer(VisualizerSpec(), hear, RadarIntensity.Normal, dark = true, animate = animate) } }
    private fun shot(): Bitmap { val v = rule.activity.findViewById<View>(android.R.id.content); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }; return b }

    @Test fun itSleepsWithNothingPlayingWakesWithMusicAndSettlesAgain() {
        rule.mainClock.autoAdvance = false
        show(); rule.mainClock.advanceTimeBy(1_000)
        assertEquals("one source", 1, music.starts); val quiet = shot()
        rule.mainClock.advanceTimeBy(3_000); assertTrue("at rest nothing changes", same(quiet, shot()))
        rule.runOnIdle { music.play(MusicState.Heard) }; rule.mainClock.advanceTimeBy(1_500)
        val a = shot(); val reads = music.reads; assertFalse("music moves it", same(quiet, a)); assertTrue("reads $reads", reads in 25..50)
        rule.mainClock.advanceTimeBy(1_000); assertFalse(same(a, shot())); assertTrue("about thirty a second: ${music.reads - reads}", music.reads - reads in 20..34)
        rule.runOnIdle { music.play(MusicState.Quiet) }; rule.mainClock.advanceTimeBy(9_000)
        val rest = shot(); rule.mainClock.advanceTimeBy(2_000); assertTrue("and it comes to rest", same(rest, shot()))
        rule.runOnIdle { WallpaperDrive.publish("test", 0.9f) }; rule.mainClock.advanceTimeBy(1_500); assertFalse("an outside level wakes it too", same(rest, shot()))
    }

    @Test fun itHearsOnlyWithBothTheSwitchAndThePermission() {
        rule.mainClock.autoAdvance = false; hear = true
        show(); rule.mainClock.advanceTimeBy(200); assertEquals("the switch alone is not enough", false, music.heard)
        shadowOf(rule.activity.application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); rule.mainClock.advanceTimeBy(200); assertEquals("not in front: it lets go of the sound", music.starts, music.stops)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED); rule.mainClock.advanceTimeBy(500); assertEquals(true, music.heard)
        rule.runOnIdle { hear = false }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); assertEquals("the switch off lets go of the sound at once", false, music.heard)
    }

    @Test fun NFR_14_reducedMotionAndStillCopiesTouchNoSound() {
        ReducedMotionTesting.force(MotionPrefs(0f, 0f, 0f)); show(); rule.waitForIdle(); assertEquals(0, music.starts); assertTrue(light(shot()) > 0.002)
        ReducedMotionTesting.force(null); animate = false; rule.waitForIdle(); assertEquals(0, music.starts)
    }

    // -------------------------------------------------------------------------------- the picker

    @Test fun thePickerOffersThemAndAsksWithTheExplanationFirst() {
        ReducedMotionTesting.force(MotionPrefs(0f, 0f, 0f))
        var prefs by mutableStateOf(LauncherPrefs()); val asked = ArrayList<GrantKind>(); GrantHooks.interceptor = { k, _ -> asked += k }
        rule.setContent { Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { BackgroundPane(prefs, WallpaperSurface.Glance) { f -> prefs = f(prefs) } } }
        rule.onNodeWithText("Music visualizer").performScrollTo().performClick(); rule.waitForIdle(); assertEquals(WallpaperKind.Music, prefs.glanceWallpaperKind)
        for (s in VisualizerStyle.entries) { rule.onNodeWithTag("cfg.visualizer.${s.id}").performScrollTo().performClick(); rule.waitForIdle(); assertEquals(s, prefs.glanceMusic.style) }
        rule.onNodeWithText("Ember").performScrollTo().performClick(); rule.waitForIdle(); assertEquals(VisualizerColours.Ember, prefs.glanceMusic.colours)
        rule.onNodeWithText("Move to the sound").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals("the explanation comes before Android's question", listOf(GrantKind.Music), asked); assertFalse("nothing is on until it is allowed", prefs.musicHear)
        save(shot(), "pane")
    }

    @Test fun theSummaryNamesTheOneInUse() {
        val p = LauncherPrefs().withWallpaper(WallpaperSurface.Glance, Wallpaper(WallpaperKind.Music, music = VisualizerSpec(VisualizerStyle.Wormhole)))
        assertEquals("Music visualizer: Wormhole", wallpaperSummary(Wallpaper(p.glanceWallpaperKind, music = p.glanceMusic)) { it })
        assertTrue(HyleColors.Ink.alpha > 0f)
    }
}
