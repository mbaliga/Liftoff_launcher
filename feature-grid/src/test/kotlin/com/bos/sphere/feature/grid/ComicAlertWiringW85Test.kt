package com.bos.sphere.feature.grid

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bos.sphere.core.signals.BatteryState
import com.bos.sphere.core.signals.FixedBatterySource
import com.bos.sphere.core.signals.FixedSignalSource
import com.bos.sphere.core.signals.SignalState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config

/** Wave 85 (comicAlert): low battery and low signal are separate, distinguishable causes - the layer announces whichever is live, and draws nothing while off or while neither is low. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
class ComicAlertWiringW85Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(on: Boolean, battery: BatteryState, signal: SignalState) {
        rule.setContent {
            CompositionLocalProvider(
                LocalBatterySource provides FixedBatterySource(battery),
                LocalSignalSource provides FixedSignalSource(signal),
            ) {
                ComicAlertLayer(on = on, dark = true)
            }
        }
        rule.waitForIdle()
    }

    @Test fun W85_lowBatteryAloneAnnouncesTheBatteryCause() {
        show(on = true, battery = BatteryState(10, charging = false), signal = SignalState.forced(4))
        rule.onNode(hasContentDescription("Battery is low")).assertExists()
    }

    @Test fun W85_lowSignalAloneAnnouncesTheSignalCause() {
        show(on = true, battery = BatteryState(80, charging = false), signal = SignalState.NoSignal)
        rule.onNode(hasContentDescription("Signal is low")).assertExists()
    }

    @Test fun W85_bothLowAnnouncesItsOwnDistinctCause() {
        show(on = true, battery = BatteryState(5, charging = false), signal = SignalState.NoSignal)
        rule.onNode(hasContentDescription("Battery and signal are both low")).assertExists()
    }

    @Test fun W85_neitherLowDrawsNothing() {
        show(on = true, battery = BatteryState(80, charging = false), signal = SignalState.forced(4))
        rule.onAllNodes(hasContentDescription("Battery is low")).assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("Signal is low")).assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("Battery and signal are both low")).assertCountEquals(0)
    }

    @Test fun W85_offDrawsNothingEvenWhenBothAreLow() {
        show(on = false, battery = BatteryState(5, charging = false), signal = SignalState.NoSignal)
        rule.onAllNodes(hasContentDescription("Battery and signal are both low")).assertCountEquals(0)
    }
}
