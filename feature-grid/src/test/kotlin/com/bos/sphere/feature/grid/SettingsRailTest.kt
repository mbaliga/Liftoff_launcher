package com.bos.sphere.feature.grid

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.bos.sphere.core.data.HomeStyle
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.ThemeVariant
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** CFG-18: preview rails inside the real settings screen must render, not come out blank. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsRailTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** The theme is one for the process: without this the cards wear whatever an earlier test left. */
    @Before fun setUp() = HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF)
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun categories() = listOf(
        SettingCategory(
            "Home", Glyphs.Apps,
            listOf(
                SettingItem.Choice("Style", Glyphs.Apps, HomeStyle.entries, HomeStyle.Grid, { it.name }, preview = {
                    OneUiVisualChoice(HomeStyle.entries, HomeStyle.Grid, {}, { it.name }, { SettingsArtHome.homeStyle.art(it) }, tag = "t.style")
                }) {},
                SettingItem.Toggle("Labels", Glyphs.Apps, true) {},
            ),
        ),
    )

    private fun shoot(name: String): Bitmap {
        rule.mainClock.advanceTimeBy(1_500)
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /**
     * Samples of the card's art that stand out from its tile. Every card is looked at by itself: the drawings are neutral ink since wave 54, so the
     * only accent colour on this screen in landscape is the check mark of the picked card, and a count over the whole screen told nothing about the cards.
     */
    private fun ink(b: Bitmap, style: HomeStyle): Int {
        val card = rule.onNodeWithTag("t.style.${style.name}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val art = card.copy(bottom = minOf(card.bottom, card.top + with(rule.density) { VisualCards.ArtHeight.toPx() }))
        assertTrue("$style's card is on screen: $card", art.width > 0f && art.height > 0f && art.right <= b.width && art.bottom <= b.height)
        fun lum(p: Int) = (299 * ((p shr 16) and 255) + 587 * ((p shr 8) and 255) + 114 * (p and 255)) / 1000
        val tile = lum(b.getPixel((art.left + 6 * rule.density.density).toInt(), art.center.y.toInt()))
        var n = 0
        for (y in art.top.toInt() until art.bottom.toInt() step 3) for (x in art.left.toInt() until art.right.toInt() step 3) if (kotlin.math.abs(lum(b.getPixel(x, y)) - tile) > 50) n++
        return n
    }

    private fun assertEveryCardIsDrawn(b: Bitmap) = HomeStyle.entries.forEach { s -> val n = ink(b, s); assertTrue("$s's card holds its drawing, got $n samples", n > 40) }

    private fun run(initial: Int = 0): Bitmap {
        rule.mainClock.autoAdvance = false
        rule.setContent { SettingsSpace(visible = true, categories = categories(), initialCategory = initial, sounds = null, onClose = {}, modifier = Modifier.fillMaxSize()) }
        return shoot("cfg18-settings-rail-" + rule.activity.resources.configuration.screenWidthDp)
    }

    @Test @Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
    fun CFG_18_railRendersInsideTheSettingsScreenPortrait() {
        assertEveryCardIsDrawn(run())
    }

    @Test @Config(sdk = [34], qualifiers = "w891dp-h411dp-land-xhdpi")
    fun CFG_18_railRendersInsideTheSettingsScreenLandscape() {
        assertEveryCardIsDrawn(run())
    }
}
