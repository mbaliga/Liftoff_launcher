package com.bos.sphere.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bos.sphere.core.data.HubNotification
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Wave 87 (owner device screenshot, hand-circled: "The icons are spilling out of the black background bulge-
 * expand that shape."): screenshots the real rail, against a distinctive page background like the owner's
 * screenshot, at both the minimum (4 apps) and worst-case (6 apps, the rail's own cap) item counts - the icons
 * closest to the tapering top/bottom tips are what spilled. Read and judged rather than asserted on bounds, same
 * as EdgeBulgeShapeShotW60Test: the bulge tapers to zero width at its own tips by construction, so a pixel-exact
 * "no background inside the rail's rect" assertion flags that taper itself as a false positive. Screenshots:
 * `build/screenshots/w87_rail_*.png`. See docs/decisions/launchpadRailEdgeBulge4.md.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-port-xhdpi")
class LaunchpadRailEdgeBulgeW87ShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun bitmap(): Bitmap {
        val win = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(win.width, win.height, Bitmap.Config.ARGB_8888)
        val latch = java.util.concurrent.CountDownLatch(1)
        var status = -1
        val thread = android.os.HandlerThread("copy").also { it.start() }
        rule.runOnUiThread { android.view.PixelCopy.request(rule.activity.window, bmp, { status = it; latch.countDown() }, android.os.Handler(thread.looper)) }
        org.junit.Assert.assertTrue("window copy finished", latch.await(10, java.util.concurrent.TimeUnit.SECONDS))
        thread.quit()
        org.junit.Assert.assertEquals(android.view.PixelCopy.SUCCESS, status)
        val content = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val o = IntArray(2).also { content.getLocationInWindow(it) }
        return Bitmap.createBitmap(bmp, o[0], o[1], content.width, content.height)
    }

    private fun items(n: Int) = (1..n).map { i ->
        HubNotification(
            id = "$i", key = "k$i", source = "App$i", title = "t", summary = "s", timestamp = i.toLong(),
            packageName = "com.example.app$i", appLabel = "App $i", unread = true,
        )
    }

    private fun shoot(name: String, count: Int) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF123120))) {
                Box(Modifier.align(Alignment.CenterStart)) {
                    LaunchpadRail(onOpen = {}, source = flowOf(items(count)), accessOverride = true)
                }
            }
        }
        rule.mainClock.advanceTimeBy(300)
        val img = bitmap()
        File(outDir, "$name.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun w87_railWithFourApps() = shoot("w87_rail_four_apps", 4)

    @Test fun w87_railWithSixApps_worstCase() = shoot("w87_rail_six_apps_worst_case", 6)
}
