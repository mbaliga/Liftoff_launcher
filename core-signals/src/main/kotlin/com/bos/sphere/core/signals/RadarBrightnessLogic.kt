package com.bos.sphere.core.signals

import com.bos.sphere.core.data.RadarBrightnessSource

/** Wave 93: the living wallpaper's brightness when [RadarBrightnessSource] follows something, pure so it is JVM-tested. */
object RadarBrightnessLogic {
    /** Never dimmer than this: a dead battery or no signal still reads as very dim, not off. */
    const val FLOOR = 0.12f

    /** Concentration moves often, so it moves the light less. */
    const val CONCENTRATION_FLOOR = 0.35f

    /** [percent] 0..100 mapped to [FLOOR]..1, linearly; null (not known yet) reads as full brightness, never guessed low. */
    fun fromPercent(percent: Int?): Float = if (percent == null) 1f else FLOOR + (1f - FLOOR) * (percent.coerceIn(0, 100) / 100f)

    /** No reading is full brightness: the wallpaper as the person set it. */
    private fun fromConcentration(level: Float?): Float = if (level == null || level.isNaN()) 1f else CONCENTRATION_FLOOR + (1f - CONCENTRATION_FLOOR) * level.coerceIn(0f, 1f)

    fun fraction(source: RadarBrightnessSource, battery: BatteryState?, signal: SignalState?, concentration: Float? = null): Float = when (source) {
        RadarBrightnessSource.Fixed -> 1f
        RadarBrightnessSource.Battery -> fromPercent(battery?.percent?.takeIf { it >= 0 })
        RadarBrightnessSource.Signal -> fromPercent(signal?.let { it.level * 100 / 4 })
        RadarBrightnessSource.ConcentrationDims -> fromConcentration(concentration?.let { 1f - it })
        RadarBrightnessSource.ConcentrationLights -> fromConcentration(concentration)
    }
}
