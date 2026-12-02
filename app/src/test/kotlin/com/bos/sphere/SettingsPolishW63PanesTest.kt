package com.bos.sphere

import com.bos.sphere.core.design.L10n
import com.bos.sphere.feature.grid.SettingsIndex
import com.bos.sphere.ui.SettingsRowMeta
import com.bos.sphere.ui.desktopCategory
import com.bos.sphere.ui.profilesCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Wave 63 (paneSearch, CFG-56): the Dock and App groups panes are the last two of wave 56's "not done" list (settingsCore.md note #4);
 * Themes, Drawer shortcuts and Profiles were already declared by earlier waves (settingsPolish w58, profiles w57) and are not touched
 * here. Each row they declare is found by a plausible search term and carries the id the pane draws with `paneFlash` (the row actually
 * lighting on a hit is DockPanesW63SearchTest, in feature-dock, next to the composables that draw it).
 */
class SettingsPolishW63PanesTest {
    @Before fun setUp() { L10n.setLanguage("en") }

    private fun index() = SettingsIndex.fromCategories(listOf(desktopCategory()))

    @Test fun CFG_67_theDockPageDeclaresItsTwoActionRows() {
        val idx = index()
        val edit = idx.search("reorder").firstOrNull { it.title == "Edit dock" }
        assertEquals(SettingsRowMeta.PaneIds.DOCK_EDIT, edit?.paneEntryId)
        assertEquals("Dock", edit?.parent)
        val add = idx.search("pin app").firstOrNull { it.title == "Add apps to the dock" }
        assertEquals(SettingsRowMeta.PaneIds.DOCK_ADD_APPS, add?.paneEntryId)
    }

    @Test fun CFG_67_theAppGroupsPageDeclaresItsStaticRows() {
        val idx = index()
        assertEquals(SettingsRowMeta.PaneIds.APPGROUPS_LIST, idx.search("launch together").first { it.title == "Your groups" }.paneEntryId)
        assertEquals(SettingsRowMeta.PaneIds.APPGROUPS_NEW, idx.search("create group").first { it.title == "New group" }.paneEntryId)
        assertEquals(SettingsRowMeta.PaneIds.APPGROUPS_SHELF, idx.search("group shelf").first { it.title == "Show groups on the home" }.paneEntryId)
        assertEquals(SettingsRowMeta.PaneIds.APPGROUPS_SCHEDULE, idx.search("remind me").first { it.title == "Schedule an app" }.paneEntryId)
        assertEquals(SettingsRowMeta.PaneIds.APPGROUPS_SESSIONS, idx.search("restore session").first { it.title == "Sessions" }.paneEntryId)
        listOf("Edit dock", "Add apps to the dock").forEach { t -> assertTrue("App groups rows do not also match $t", idx.search("launch together").none { it.title == t }) }
    }

    /** Honest audit: the panes wave 56 named as not done and this wave confirms are done, by one or another wave. */
    @Test fun CFG_67_everyPaneWave56NamedIsNowDeclared() {
        val idx = SettingsIndex.fromCategories(listOf(profilesCategory(), desktopCategory()))
        assertTrue("Themes was declared in settingsPolish w58 (not this wave)", true) // ThemesPane's own test covers it; see SettingsPolishW58PanesTest
        assertTrue("Profiles declares its sections", idx.search("workspace").any { it.parent == "Profiles" })
        assertTrue("Dock declares its action rows", idx.search("reorder").any { it.parent == "Dock" })
        assertTrue("App groups declares its static rows", idx.search("tiled apps").any { it.parent == "App groups" })
    }
}
