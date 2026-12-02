package com.bos.sphere.feature.dock

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bos.sphere.core.capabilities.Tier
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.ThemeVariant
import com.bos.sphere.core.launch.AppGroup
import com.bos.sphere.core.launch.GroupLayout
import com.bos.sphere.core.launch.LaunchRequest
import com.bos.sphere.core.launch.LaunchTarget
import com.bos.sphere.feature.grid.LocalPaneFlash
import com.bos.sphere.feature.grid.PaneFlashed
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Wave 63 (paneSearch, CFG-56): the last two of wave 56's "not done" pane-search panes, Dock and App groups (settingsCore.md note #4).
 * Each declares its static rows as [com.bos.sphere.feature.grid.PaneEntry]s in `desktopCategory()` (app module) and draws them with the
 * matching id here, so a Settings search hit lights the right row (the groups and sessions themselves are not declared: they are the
 * user's own data, the same choice wave 58 made for Profiles' "Your profiles" list).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp-port-xhdpi")
class DockPanesW63SearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Hooks : WorkspaceHooks {
        override fun captureHome(): String? = null
        override fun applyHome(arrangement: String?) {}
    }
    private var seq = 0
    private fun manager(groups: Boolean = false): WorkspaceManager {
        val m = WorkspaceManager(InMemoryWorkspaceStore(), { Hooks() }, newId = { "id${seq++}" })
        if (groups) {
            m.saveGroup(AppGroup("Morning", listOf(LaunchRequest(apps[0].target), LaunchRequest(apps[1].target)), GroupLayout.Tile, "g1"))
        }
        return m
    }
    private val apps = listOf("Alpha", "Bravo").map { PanelApp("k$it", it, "p.$it", LaunchTarget("p.$it", null, 0)) }

    @Before fun setUp() { L10n.setLanguage("en"); HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF); DockInput.dialogHook = {} }

    private fun lit(which: androidx.compose.runtime.MutableState<String>, id: String) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { which.value = id }
        rule.waitForIdle()
        val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(PaneFlashed), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("one lit row for $id", 1, nodes.size)
        assertEquals(id, nodes[0].config[PaneFlashed])
    }

    @Test fun CFG_67_theDockPageLightsEditOrAddApps() {
        val m = manager()
        val which = androidx.compose.runtime.mutableStateOf(DockPageTags.EDIT)
        rule.setContent {
            CompositionLocalProvider(LocalPaneFlash provides which.value) {
                DockPagesScope { Column(Modifier.verticalScroll(rememberScrollState())) { DockSettingsContent(m, Tier.T2, apps) } }
            }
        }
        for (id in listOf(DockPageTags.EDIT, DockPageTags.ADD_APPS)) lit(which, id)
    }

    @Test fun CFG_67_theAppGroupsPageLightsItsStaticRows() {
        val m = manager(groups = true)
        val which = androidx.compose.runtime.mutableStateOf(DockPageTags.GROUP_LIST)
        rule.setContent {
            CompositionLocalProvider(LocalPaneFlash provides which.value) {
                DockPagesScope {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AppGroupsContent(m, apps, emptyList(), {}, {}, { _, _, _ -> })
                    }
                }
            }
        }
        for (id in listOf(DockPageTags.GROUP_LIST, DockPageTags.GROUP_NEW, DockPageTags.GROUP_SHELF, DockPageTags.SCHEDULE)) lit(which, id)
    }

    @Test fun CFG_67_theAppGroupsSessionsListLightsWhenASessionExists() {
        val m = manager(groups = true)
        m.saveSession(com.bos.sphere.core.launch.Session("s1", "Study", emptyList()))
        val which = androidx.compose.runtime.mutableStateOf(DockPageTags.SESSION_LIST)
        rule.setContent {
            CompositionLocalProvider(LocalPaneFlash provides which.value) {
                DockPagesScope {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AppGroupsContent(m, apps, emptyList(), {}, {}, { _, _, _ -> })
                    }
                }
            }
        }
        lit(which, DockPageTags.SESSION_LIST)
    }
}
