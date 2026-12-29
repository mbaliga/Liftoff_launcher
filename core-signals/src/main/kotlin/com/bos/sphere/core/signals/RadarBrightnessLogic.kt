package com.bos.sphere.core.signals

import com.bos.sphere.core.data.RadarBrightnessSource

/** Wave 93: the living wallpaper's brightness when [RadarBrightnessSource] is Battery or Signal, pure so it is JVM-tested. */
object RadarBrightnessLogic {
    /** Never dimmer than this: a dead battery or no signal still reads as very dim, not off. */
    const val FLOOR = 0.12f

    /** [percent] 0..100 mapped to [FLOOR]..1, linearly; null (not known yet) reads as full brightness, never guessed low. */
    fun fromPercent(percent: Int?): Float = if (percent == null) 1f else FLOOR + (1f - FLOOR) * (percent.coerceIn(0, 100) / 100f)

    fun fraction(source: RadarBrightnessSource, battery: BatteryState?, signal: SignalState?): Float = when (source) {
        RadarBrightnessSource.Fixed -> 1f
        RadarBrightnessSource.Battery -> fromPercent(battery?.percent?.takeIf { it >= 0 })
        RadarBrightnessSource.Signal -> fromPercent(signal?.let { it.level * 100 / 4 })
    }
}
