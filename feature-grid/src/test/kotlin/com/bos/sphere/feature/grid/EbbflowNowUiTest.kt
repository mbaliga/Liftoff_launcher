package com.bos.sphere.feature.grid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.bos.sphere.core.data.CalmStyle
import com.bos.sphere.core.data.Concentration
import com.bos.sphere.core.data.FixedConcentrationSource
import com.bos.sphere.core.data.IndicatorColors
import com.bos.sphere.core.data.IndicatorMetric
import com.bos.sphere.core.data.LauncherPrefs
import com.bos.sphere.core.data.RadarBrightnessSource
import com.bos.sphere.core.data.WallpaperSurface
import com.bos.sphere.core.design.HyleColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** ebbflowNow: what the calm styles and the settings show for Ebbflow's reading. Pictures go to `build/screenshots/ebbflow-*.png`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
class EbbflowNowUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun grab(name: String): Bitmap {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        File(outDir, "ebbflow-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    @Test fun theBeamGrowsWithConcentrationAndIsNeverRed() {
        rule.mainClock.autoAdvance = false
        var now by mutableStateOf(Concentration(0f, "Resting"))
        val p = LauncherPrefs()
        rule.setContent {
            val r = now.reading()
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                IndicatorLayer(r, CalmStyle.Beam, IndicatorMetric.Concentration, IndicatorColors.forMetric(IndicatorMetric.Concentration, r, p.indicatorLow, p.indicatorMid, p.indicatorHigh, p.indicatorIdle), 1f, 0.5f, Modifier.fillMaxSize())
                SampleMark(now.sample)
            }
        }
        fun light(b: Bitmap): Long { var n = 0L; for (y in 0 until b.height step 3) for (x in b.width - 24 until b.width) { val c = b.getPixel(x, y); n += android.graphics.Color.green(c); assertTrue("red leads at $x,$y", android.graphics.Color.red(c) <= android.graphics.Color.green(c) + 6) }; return n }
        rule.mainClock.advanceTimeBy(100); val rest = light(grab("beam-resting"))
        now = Concentration(1f, "Concentrating", sample = true); rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1000); val early = light(grab("beam-drifting"))
        rule.mainClock.advanceTimeBy(5000); val deep = light(grab("beam-concentrating"))
        assertTrue("$rest < $early < $deep", rest < early && early < deep)
        rule.onNodeWithText("Sample data").assertExists()
    }

    private fun pane(c: Concentration) {
        rule.setContent { CompositionLocalProvider(LocalConcentrationSource provides FixedConcentrationSource(c)) { Column(Modifier.fillMaxSize().background(HyleColors.Background).padding(16.dp)) { EbbflowPane() } } }
        rule.waitForIdle()
    }

    @Test fun thePaneSaysWhatEbbflowSaysAndMarksSampleData() {
        pane(Concentration(0.9f, "Concentrating", sample = true)); grab("pane")
        rule.onNodeWithText("Concentrating").assertExists(); rule.onNodeWithText("Sample data").assertExists(); rule.onNodeWithText("Open Ebbflow").assertExists()
    }

    @Test fun thePaneOffersNoButtonWithoutEbbflow() {
        pane(Concentration.Missing)
        rule.onNodeWithText("Ebbflow isn't on this phone").assertExists(); assertEquals(0, rule.onAllNodesWithText("Open Ebbflow").fetchSemanticsNodes().size)
    }

    @Test @Config(qualifiers = "w411dp-h2600dp-port-xhdpi") fun theWallpaperPaneOffersBothWays() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalConcentrationSource provides FixedConcentrationSource(Concentration(0.9f, "Concentrating"))) {
                Column(Modifier.fillMaxSize().background(HyleColors.Background).padding(16.dp)) { BackgroundPane(LauncherPrefs(radarBrightnessSource = RadarBrightnessSource.ConcentrationDims), WallpaperSurface.Glance) {} }
            }
        }
        rule.mainClock.advanceTimeBy(500); grab("wallpaper-pane")
        rule.onNodeWithText("Dims as I concentrate").assertExists(); rule.onNodeWithText("Brightens as I concentrate").assertExists(); rule.onNodeWithText("Open Ebbflow").assertExists()
    }
}
