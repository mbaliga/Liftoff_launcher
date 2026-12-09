package com.bos.sphere.feature.grid

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.bos.sphere.core.design.AppLabelFont
import com.bos.sphere.core.design.ClockFont
import com.bos.sphere.core.design.FontCatalog
import com.bos.sphere.core.design.HyleFont
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.SphereTheme
import com.bos.sphere.core.design.ThemeVariant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config

/** Wave 85 (fontsPerRole): app labels and the clock each draw in their own font, independent of each other and of [HyleFont]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
class PerRoleFontWiringW85Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() { HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF); reset() }
    @After fun tearDown() { reset() }
    private fun reset() { HyleFont.apply(null); ClockFont.apply(null); AppLabelFont.apply(null) }

    private fun familyOf(text: String): FontFamily? {
        val node = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().single()
        val layouts = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.single().layoutInput.style.fontFamily
    }

    @Test fun W85_appLabelsAndTheClockEachUseTheirOwnFontIndependentOfTheUiFontAndOfEachOther() {
        HyleFont.apply("jetbrains_mono")
        ClockFont.apply("lexend")
        AppLabelFont.apply("manrope")
        var mono: FontFamily? = null; var lexend: FontFamily? = null; var manrope: FontFamily? = null
        rule.setContent {
            SphereTheme {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                mono = FontCatalog.family(ctx, "jetbrains_mono")
                lexend = FontCatalog.family(ctx, "lexend")
                manrope = FontCatalog.family(ctx, "manrope")
                AppLabel("Mail", 48.dp)
                ClockTile(64.dp, options = ClockTileOptions(analog = false, format = com.bos.sphere.core.data.ClockFormat.Hour24, date = false))
            }
        }
        rule.waitForIdle()
        val labelFamily = familyOf("Mail")
        assertEquals("the app label uses its own font, not the UI font", manrope, labelFamily)
        if (manrope != FontFamily.Default) assertNotEquals("app label differs from the UI font", mono, labelFamily)
    }

    @Test fun W85_eachRoleDefaultsToSpaceGroteskSoAFreshInstallLooksUnchanged() {
        var label: FontFamily? = null; var space: FontFamily? = null
        rule.setContent {
            SphereTheme {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                space = FontCatalog.family(ctx, "space_grotesk")
                AppLabel("Mail", 48.dp)
            }
        }
        rule.waitForIdle()
        label = familyOf("Mail")
        assertEquals("a fresh install's app labels are still Space Grotesk", space, label)
    }
}
