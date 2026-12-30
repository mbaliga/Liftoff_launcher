package com.bos.sphere.core.signals

import com.bos.sphere.core.data.RadarBrightnessSource
import org.junit.Assert.assertEquals
import org.junit.Test

/** Wave 93: the living wallpaper's brightness follows battery or signal, floored so it never goes fully black. */
class RadarBrightnessLogicW93Test {
    private fun bat(pct: Int, charging: Boolean = false) = BatteryState(pct, charging)
    private fun sig(level: Int) = SignalState.forced(level)

    @Test fun W93_fixedIsAlwaysFull() {
        assertEquals(1f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Fixed, bat(0), sig(0)), 0f)
    }

    @Test fun W93_fullBatteryOrSignalIsFullBrightness() {
        assertEquals(1f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Battery, bat(100), null), 0.001f)
        assertEquals(1f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Signal, null, sig(4)), 0.001f)
    }

    @Test fun W93_emptyBatteryOrNoSignalFloorsRatherThanGoingBlack() {
        assertEquals(RadarBrightnessLogic.FLOOR, RadarBrightnessLogic.fraction(RadarBrightnessSource.Battery, bat(0), null), 0.001f)
        assertEquals(RadarBrightnessLogic.FLOOR, RadarBrightnessLogic.fraction(RadarBrightnessSource.Signal, null, SignalState.NoSignal), 0.001f)
    }

    @Test fun W93_midwayIsLinearBetweenTheFloorAndFull() {
        assertEquals(RadarBrightnessLogic.FLOOR + (1f - RadarBrightnessLogic.FLOOR) * 0.5f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Battery, bat(50), null), 0.001f)
    }

    @Test fun W93_unknownBatteryReadsAsFullNotFloor() {
        assertEquals(1f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Battery, bat(-1), null), 0.001f)
        assertEquals(1f, RadarBrightnessLogic.fraction(RadarBrightnessSource.Battery, null, null), 0.001f)
    }

    @Test fun ebbflowNow_concentrationMovesTheLightEitherWayButNeverFar() {
        val dims = RadarBrightnessSource.ConcentrationDims; val lights = RadarBrightnessSource.ConcentrationLights
        assertEquals(1f, RadarBrightnessLogic.fraction(dims, null, null, 0f), 0.001f)
        assertEquals(RadarBrightnessLogic.CONCENTRATION_FLOOR, RadarBrightnessLogic.fraction(dims, null, null, 1f), 0.001f)
        assertEquals(RadarBrightnessLogic.CONCENTRATION_FLOOR, RadarBrightnessLogic.fraction(lights, null, null, 0f), 0.001f)
        assertEquals(1f, RadarBrightnessLogic.fraction(lights, null, null, 1f), 0.001f)
        for (s in listOf(dims, lights)) assertEquals("no reading is the wallpaper as it was set", 1f, RadarBrightnessLogic.fraction(s, bat(3), sig(0), null), 0f)
    }
}
