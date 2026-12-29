package com.bos.sphere.feature.grid

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bos.sphere.core.data.DefaultCorners
import com.bos.sphere.core.data.EdgePeekStyle
import com.bos.sphere.core.data.GlanceHotspots
import com.bos.sphere.core.data.LauncherPrefs
import com.bos.sphere.core.data.MediaInfo
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.ThemeVariant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Wave 93 (edgePeekStyle = Peek, owner reference image "Reveal_status_bar"): the Peek card's own content - album art,
 * title/artist, a live progress line and the three transport targets in one open row, wider and taller than Notch's
 * targets-only body. Notch itself is untouched; see [GlanceNotchUiTest]. Screenshots go to build/screenshots/glance_notch_peek_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlanceNotchPeekUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    @After fun reset() {
        Snapshot.withMutableSnapshot { HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF) }
        L10n.setLanguage("")
        runCatching { LauncherInput.focus.nodes().map { it.id }.forEach(LauncherInput.focus::unregister) }
    }

    private fun shoot(name: String) {
        rule.mainClock.advanceTimeBy(300)
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { Canvas(bmp).also { it.drawColor(android.graphics.Color.BLACK); view.draw(it) } }
        File(outDir, "glance_notch_peek_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val playing = MediaInfo(
        "Night Swim", "Low Tide", "pkg.music", playing = true, canPrev = true, canNext = true,
        positionMs = 64_000L, durationMs = 214_000L, positionUpdateTime = android.os.SystemClock.elapsedRealtime(), playbackSpeed = 1f,
    )
    private fun hotspots() = DefaultCorners.filterKeys { it in GlanceHotspots.ALL }.map { (c, slot) -> Hotspot(c, GlanceHotspots.itemOf(slot)!!) }

    private fun glance(media: MediaInfo = playing, clicks: IntArray = IntArray(4)) = rule.setContent {
        GlanceHomeForTest(
            prefs = LauncherPrefs(edgePeekStyle = EdgePeekStyle.Peek), media = media, hotspots = hotspots(), appsByKey = emptyMap(),
            hasLaunchpad = true,
            onRun = { _, _ -> }, onPrevious = { clicks[1]++ }, onPlayPause = { clicks[2]++ }, onNext = { clicks[3]++ },
            modifier = Modifier.fillMaxSize(),
        )
    }

    private fun popIn() {
        rule.onNodeWithContentDescription("Now playing", substring = true).performClick()
        rule.mainClock.advanceTimeBy(700)
    }

    private fun notch() = rule.onNodeWithTag("glance.notch", useUnmergedTree = true)
    private fun density() = rule.activity.resources.displayMetrics.density

    @Test @Config(sdk = [35], qualifiers = "w411dp-h891dp-port-xhdpi")
    fun CFG_93_thePeekCardShowsArtTitleArtistAndAProgressLineAndIsWiderThanTheNotch() {
        glance()
        popIn()
        val d = density()
        val b = notch().fetchSemanticsNode().boundsInRoot
        assertEquals("flush with the physical top", 0f, b.top, 0.5f)
        assertEquals("Peek is wider than Notch's 58 percent share", 411f * 0.76f, b.width / d, 1f)
        rule.onNodeWithTag("glance.peek.art", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Night Swim", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Low Tide", substring = true, useUnmergedTree = true).assertExists()
        val progress = rule.onNodeWithTag("glance.peek.progress", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the progress line sits under the title/artist, inside the card", progress.top > b.top && progress.bottom <= b.bottom + 1f)
        shoot("portrait_dark_playing")
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h891dp-port-xhdpi")
    fun CFG_93_theThreeTransportTargetsStillCallTheSameFunctions() {
        val clicks = IntArray(4)
        glance(playing.copy(playing = false), clicks = clicks)
        popIn()
        rule.onNodeWithContentDescription("Play").performClick()
        rule.onNodeWithContentDescription("Previous").performClick()
        rule.onNodeWithContentDescription("Next").performClick()
        assertEquals(listOf(1, 1, 1), listOf(clicks[1], clicks[2], clicks[3]))
    }

    @Test @Config(sdk = [35], qualifiers = "w411dp-h891dp-port-xhdpi")
    fun CFG_93_withNoArtworkTheArtTileShowsAPlainMusicGlyphInstead() {
        glance(playing.copy(artwork = null))
        popIn()
        rule.onNodeWithTag("glance.peek.art", useUnmergedTree = true).assertExists()
        shoot("portrait_dark_no_artwork")
    }
}
