package com.bos.sphere.core.design

import org.junit.Assert.assertEquals
import org.junit.Test

/** Wave 85 (fontsPerRole): titles, the clock and app labels each have their own font, independent of [HyleFont] and of each other. */
class PerRoleFontW85Test {

    @Test fun W85_eachRoleDefaultsToSpaceGroteskAndAnUnknownIdIsTheDefault() {
        assertEquals("space_grotesk", TitleFont.id)
        assertEquals("space_grotesk", ClockFont.id)
        assertEquals("space_grotesk", AppLabelFont.id)
        TitleFont.apply("nonsense"); assertEquals("space_grotesk", TitleFont.id)
        ClockFont.apply(null); assertEquals("space_grotesk", ClockFont.id)
    }

    @Test fun W85_eachRoleIsLiveStateIndependentOfTheOthersAndOfHyleFont() {
        try {
            HyleFont.apply("inter")
            TitleFont.apply("jetbrains_mono")
            ClockFont.apply("lexend")
            AppLabelFont.apply("manrope")
            assertEquals("inter", HyleFont.id)
            assertEquals("jetbrains_mono", TitleFont.id)
            assertEquals("lexend", ClockFont.id)
            assertEquals("manrope", AppLabelFont.id)
        } finally {
            HyleFont.apply(null); TitleFont.apply(null); ClockFont.apply(null); AppLabelFont.apply(null)
        }
    }
}
