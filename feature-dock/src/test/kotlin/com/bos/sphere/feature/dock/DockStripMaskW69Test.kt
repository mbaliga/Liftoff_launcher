package com.bos.sphere.feature.dock

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.bos.sphere.core.data.DockStyle
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.ThemeVariant
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Wave 69 (owner screenshot: scrolling the dock made icons disappear behind a straight edge
 * instead of the capsule's own curve): proves `Strip`'s content is actually masked to the
 * capsule shape, not just that the background draws rounded - by sampling a real pixel.
 *
 * Only the two rest positions (scroll = 0 or maxValue) are protected by `Strip`'s own static end
 * padding (`cornerClearance`, W62); any position in between puts whichever icon currently sits at
 * the physical edge flush against the viewport boundary, inside the rounded-corner cutout zone,
 * with no padding of its own. That is where a square, unclipped icon shows through the curve.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h400dp-port-xhdpi")
class DockStripMaskW69Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val wallColor = Color(0xFF123456)
    private val tileColor = Color(0xFFE5484D)

    @Before fun setUp() { L10n.setLanguage("en"); DockInput.dialogHook = {}; HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF) }
    @After fun tearDown() { HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF) }

    private fun content(n: Int) = DockContent(
        pinned = (0 until n).map { DockItem(DockItemRef.app("app$it"), "App ${"ABCDEFGHIJKLMNOP"[it]}", false) },
        recent = emptyList(), showEnableRow = false, showRecentSection = false, collapsed = false,
    )

    @Composable private fun Scene() {
        // TopStart with no size constraint on the rail: it wraps its own content, so its top-left corner lands
        // exactly at the view's own (0, 0) - a known, fixed pixel, no detection needed.
        Box(Modifier.fillMaxSize().background(wallColor), Alignment.TopStart) {
            DockRail(content(16), DockEdge.Bottom, "Home", expanded = true, focusRequest = 0, showNumbers = false, actions = DockActions(), style = DockStyle.Standard, dark = true) { _, s ->
                Box(Modifier.size(s).background(tileColor))
            }
        }
    }

    /**
     * A pixel at the strip's physical left edge, roughly mid-height on the icon row (y = 50 of a ~144 px tall
     * rail): close enough to x = 0 and far enough from the capsule's own vertical center to sit outside its
     * quarter-circle corner (radius = height / 2) - exactly where an unclipped icon's square edge would show.
     */
    private fun cornerPixel(view: android.view.View): Int {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        return bmp.getPixel(1, 50)
    }

    @Test fun W69_midScrollLeavesTheEdgeIconMaskedByTheCapsuleCurveNotASquareClip() {
        rule.setContent { Scene() }
        rule.waitForIdle()
        // Scroll past the rest position (which the W62 end-padding already protects) to an intermediate position,
        // where whatever icon now sits flush against the viewport's physical left edge has no clearance of its own.
        rule.onNodeWithContentDescription("Dock").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(-260f, 0f)) }
        rule.waitForIdle()
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val pixel = cornerPixel(view)
        rule.onNodeWithContentDescription("Dock").performTouchInput { up() }
        // Masked by the curve: the corner pixel reads the wall behind the dock, never the icon tile's own color.
        assertTrue("corner pixel $pixel should not be the icon tile color - the capsule curve should mask it", pixel != tileColor.toArgb())
    }
}
