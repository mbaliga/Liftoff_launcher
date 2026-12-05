package com.bos.sphere.core.capabilities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityEvaluatorTest {
    private val phone = CapabilityInputs(apiLevel = 34, windowWidthDp = 411)
    private val ext = DisplayInfo(2, "HDMI", 3840, 2160, 320, isDefault = false, canHostTasks = true)
    private val main = DisplayInfo(0, "Built-in", 1080, 2400, 420, isDefault = true, canHostTasks = true)

    @Test fun phone_is_t1() = assertEquals(Tier.T1, CapabilityEvaluator.tier(phone))
    @Test fun large_window_is_t2() = assertEquals(Tier.T2, CapabilityEvaluator.tier(phone.copy(windowWidthDp = 840)))
    @Test fun keyboard_makes_t2() = assertEquals(Tier.T2, CapabilityEvaluator.tier(phone.copy(hasKeyboard = true)))
    @Test fun pointer_makes_t2() = assertEquals(Tier.T2, CapabilityEvaluator.tier(phone.copy(hasPointer = true)))
    @Test fun external_display_needs_android_16_for_t3() {
        val i = phone.copy(displays = listOf(main, ext))
        assertEquals(Tier.T1, CapabilityEvaluator.tier(i))
        assertEquals(Tier.T3, CapabilityEvaluator.tier(i.copy(apiLevel = 36)))
    }
    @Test fun desktop_windowing_is_t3_on_36() = assertEquals(Tier.T3, CapabilityEvaluator.tier(phone.copy(apiLevel = 36, desktopWindowing = true)))
    @Test fun presentation_display_does_not_host_tasks() {
        val pres = ext.copy(canHostTasks = false)
        assertEquals(Tier.T1, CapabilityEvaluator.tier(phone.copy(apiLevel = 36, displays = listOf(main, pres))))
    }

    @Test fun grants_off_by_default_with_fix_text() {
        val c = CapabilityEvaluator.evaluate(phone).first { it.id == "notification_access" }
        assertEquals(CapState.Off, c.state)
        assertTrue(c.fix!!.isNotBlank())
    }
    @Test fun private_space_needs_android_15_and_home_role() {
        assertEquals(CapState.Off, CapabilityEvaluator.evaluate(phone).first { it.id == "private_space" }.state)
        assertEquals(CapState.On, CapabilityEvaluator.evaluate(phone.copy(apiLevel = 35, isHomeRole = true)).first { it.id == "private_space" }.state)
    }
    @Test fun the_no_rows_stay_off() {
        val off = CapabilityEvaluator.evaluate(phone.copy(apiLevel = 36)).filter { it.access == Access.No }
        assertTrue(off.isNotEmpty() && off.all { it.state == CapState.Off && it.reason != null })
    }
    @Test fun report_text_lists_every_row() {
        val i = phone
        val text = CapabilityEvaluator.asText(i)
        CapabilityEvaluator.evaluate(i).forEach { assertTrue(it.title, text.contains(it.title)) }
    }
    @Test fun a_mirrored_only_display_does_not_count_as_an_external_surface() {
        // Same mirror shape as MirroredTierTest: non-default, cannot host tasks, same pixels as the default display.
        val mirror = main.copy(id = 3, name = "HDMI", isDefault = false, canHostTasks = false)
        val i = phone.copy(displays = listOf(main, mirror))
        val rows = CapabilityEvaluator.evaluate(i)
        assertEquals(CapState.Off, rows.first { it.id == "launch_display" }.state)
        assertTrue(rows.first { it.id == "launch_display" }.reason != null)
    }

    @Test fun a_mirrored_display_cannot_turn_on_external_desktop_even_with_desktop_windowing() {
        // apiLevel high enough and desktopWindowing on, so tier is T3, but the only other display is a mirror,
        // not a real external surface - the report must not claim a desktop surface is live on it.
        val mirror = main.copy(id = 3, name = "HDMI", isDefault = false, canHostTasks = false)
        val i = phone.copy(apiLevel = 36, desktopWindowing = true, displays = listOf(main, mirror))
        assertEquals(Tier.T3, CapabilityEvaluator.tier(i))
        val row = CapabilityEvaluator.evaluate(i).first { it.id == "external_desktop" }
        assertEquals(CapState.Off, row.state)
        assertTrue(row.reason != null)
    }

    @Test fun private_space_has_no_leftover_reason_or_fix_once_it_is_on() {
        val row = CapabilityEvaluator.evaluate(phone.copy(apiLevel = 35, isHomeRole = true)).first { it.id == "private_space" }
        assertEquals(CapState.On, row.state)
        assertEquals(null, row.reason)
        assertEquals(null, row.fix)
    }

    @Test fun CFG_08_everyRowOfTheSection3TableHasAReportRow() {
        val ids = CapabilityEvaluator.evaluate(phone).map { it.id }.toSet()
        // One id per row of the spec's platform table (section 3), in table order.
        val table = listOf("home_role", "launcher_apps", "pin_shortcuts", "widgets", "notification_access", "usage_access", "launch_display",
            "launch_bounds", "windowing_mode", "launch_adjacent", "window_mgmt", "recents", "external_desktop", "global_keys", "toggle_radios",
            "open_shade", "clipboard_history", "folders", "background_launch", "system_handoff")
        assertEquals(emptyList<String>(), table.filter { it !in ids })
        assertTrue(CapabilityEvaluator.evaluate(phone).filter { it.state == CapState.Off }.all { it.reason != null })
    }
}
