package com.bos.sphere.feature.grid

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bos.sphere.core.quality.TraceSections
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTrace

/**
 * PAL-01 regression: opening the palette with a pre-typed query (the home screen's type-to-search entry point) must
 * not fire a bogus `paletteKeystroke` span for the open itself — only `query.isEmpty()` guarded that before, so a
 * non-empty initial query slipped through. See PaletteTrace.kt's `PaletteTraceEffects`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PaletteTraceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun resetTrace() = ShadowTrace.reset()

    private fun keystrokeSections() = ShadowTrace.getPreviousAsyncSections().filter { it.sectionName == TraceSections.PALETTE_KEYSTROKE }

    @Test fun PAL_01_openingWithAPreTypedQueryDoesNotEmitAKeystrokeSpan() {
        rule.setContent { PaletteTraceEffects(query = "a") }
        rule.waitForIdle()

        assertTrue("opening with a pre-typed query must not record a paletteKeystroke span", keystrokeSections().isEmpty())
    }

    @Test fun PAL_01_openingEmptyThenEditingStillEmitsAKeystrokeSpan() {
        var query by mutableStateOf("")
        rule.setContent { PaletteTraceEffects(query = query) }
        rule.waitForIdle()
        assertTrue("the initial empty query must not record a span either", keystrokeSections().isEmpty())

        query = "a"
        rule.waitForIdle()

        assertFalse("an actual edit after the open must still record a paletteKeystroke span", keystrokeSections().isEmpty())
    }

    @Test fun PAL_01_editingAfterAPreTypedOpenStillEmitsAKeystrokeSpan() {
        var query by mutableStateOf("a")
        rule.setContent { PaletteTraceEffects(query = query) }
        rule.waitForIdle()
        assertTrue("the pre-typed open itself must not record a span", keystrokeSections().isEmpty())

        query = "ab"
        rule.waitForIdle()

        assertFalse("a real keystroke after a pre-typed open must still record a paletteKeystroke span", keystrokeSections().isEmpty())
    }
}
