package com.bos.sphere.core.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Wave 85 (fontsPerRole): titles, the clock and app labels each have their own stored font, independent of `uiFont` ("settings / body
 * text"). Each defaults to Space Grotesk - the exact behaviour `uiFont`/titles already had before this wave - and is persisted and
 * exported/imported the same way `uiFont` is (`UiFontW52Test`).
 */
class PerRoleFontW85Test {
    @Test fun W85_eachRoleDefaultsToSpaceGroteskIndependentlyOfUiFont() {
        val p = LauncherPrefs(uiFont = "jetbrains_mono")
        assertEquals("space_grotesk", p.fontTitles)
        assertEquals("space_grotesk", p.fontClock)
        assertEquals("space_grotesk", p.fontAppLabels)
    }

    @Test fun W85_eachRoleSurvivesTheSettingsFileExportAndImport() {
        val doc = SettingsCodec.encode(LauncherPrefs(fontTitles = "inter", fontClock = "lexend", fontAppLabels = "manrope"))
        val prefsJson = doc.getJSONObject("prefs")
        assertEquals("inter", prefsJson.getString("fontTitles"))
        assertEquals("lexend", prefsJson.getString("fontClock"))
        assertEquals("manrope", prefsJson.getString("fontAppLabels"))
        val decoded = SettingsCodec.decode(doc).prefs
        assertEquals("inter", decoded.fontTitles)
        assertEquals("lexend", decoded.fontClock)
        assertEquals("manrope", decoded.fontAppLabels)
    }

    @Test fun W85_aFileWithoutTheseFieldsIsTheDefault() {
        val none = JSONObject().put("prefs", JSONObject().put("themeMode", "Dark"))
        val decoded = SettingsCodec.decode(none).prefs
        assertEquals("space_grotesk", decoded.fontTitles)
        assertEquals("space_grotesk", decoded.fontClock)
        assertEquals("space_grotesk", decoded.fontAppLabels)
    }

    @Test fun W85_eachRoleIsReadBackFromThePreferenceFileIndependentlyOfUiFont() {
        val sp = MapSharedPreferences()
        LauncherPrefsStore(sp).update { it.copy(uiFont = "dm_sans", fontTitles = "lexend", fontClock = "manrope", fontAppLabels = "atkinson") }
        assertEquals("dm_sans", sp.all["uiFont"])
        assertEquals("lexend", sp.all["fontTitles"])
        assertEquals("manrope", sp.all["fontClock"])
        assertEquals("atkinson", sp.all["fontAppLabels"])
        val read = LauncherPrefsStore(sp).prefs.value
        assertEquals("dm_sans", read.uiFont)
        assertEquals("lexend", read.fontTitles)
        assertEquals("manrope", read.fontClock)
        assertEquals("atkinson", read.fontAppLabels)
    }

    @Test fun W85_everyRoleFieldIsAPlainPreferenceFieldPrefsResetKnowsAbout() {
        assertEquals(setOf("fontTitles", "fontClock", "fontAppLabels"), setOf("fontTitles", "fontClock", "fontAppLabels") intersect PrefsReset.names.toSet())
    }
}
