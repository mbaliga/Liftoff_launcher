package com.bos.sphere.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.bos.sphere.core.data.AppPolicy
import com.bos.sphere.core.data.DeliveryMode
import com.bos.sphere.core.data.HubNotification
import com.bos.sphere.core.data.LaunchpadPrefs
import com.bos.sphere.core.data.LaunchpadViewBuilder
import com.bos.sphere.feature.launchpad.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DigestWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val now = 1_710_000_000_000L
    private val zone = ZoneOffset.UTC

    private fun access(on: Boolean) = android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", if (on) "${app.packageName}/x.Listener" else "")
    @Before fun grantAccess() { access(true) }

    private fun n(key: String, pkg: String, label: String, title: String, agoMin: Long) =
        HubNotification(id = key, key = key, source = label, title = title, summary = "", timestamp = now - agoMin * 60_000, packageName = pkg, appLabel = label)

    private fun view(items: List<HubNotification>, vararg policies: AppPolicy) =
        LaunchpadViewBuilder.build(items, emptyList(), LaunchpadPrefs(), policies.toList(), emptyMap(), now, zone)

    @Test fun STR_11_releasedDigestItemsBecomeRowsNewestFirstCappedAtTheMost() {
        val items = (1..10).map { n("k$it", "demo.mail", "Mail", "Mail $it", 60L + it) }
        val p = AppPolicy("demo.mail", DeliveryMode.Digest, listOf(15 * 60))   // released at 15:00; now is 16:00, the items are older
        val m = DigestWidgetLogic.model(view(items, p), now, zone)
        assertEquals(DigestWidgetLogic.MAX_ROWS, m.rows.size)
        assertEquals("Mail · Mail 1", m.rows.first())
        assertEquals("10 in the digest", m.summary)
        assertEquals("without the titles", listOf("Mail · 10"), m.apps)
    }

    @Test fun STR_11_heldItemsAreCountedWithTheirReleaseTimeNotShown() {
        val items = listOf(n("a", "demo.chat", "Chat", "Hi", 5))
        val p = AppPolicy("demo.chat", DeliveryMode.Digest, listOf(23 * 60 + 59))
        val v = view(items, p)
        val m = DigestWidgetLogic.model(v, now, zone)
        assertTrue(m.rows.isEmpty())
        assertTrue(m.summary, m.summary.startsWith("1 held for the digest at "))
    }

    @Test fun STR_11_emptyDigestSaysSo() {
        val m = DigestWidgetLogic.model(view(emptyList()), now, zone)
        assertEquals(DigestWidgetLogic.EMPTY, m.summary)
        assertTrue(m.rows.isEmpty())
    }

    @Test fun STR_11_remoteViewsCarryTheModelAndHideUnusedRows() {
        val model = DigestWidgetModel("Digest", "2 in the digest", listOf("Mail · One", "Chat · Two"), listOf("Mail · 1", "Chat · 1"))
        fun draw(shown: Boolean, size: DigestSize) = DigestWidget.views(app, model, 7, shown, size).apply(app, FrameLayout(app))
        val hidden = draw(shown = false, DigestSize.Rows4)
        assertEquals("titles wait for Show", "Mail · 1", hidden.findViewById<TextView>(R.id.digest_row0).text.toString())
        assertEquals("Show", hidden.findViewById<TextView>(R.id.digest_switch).text.toString())
        assertEquals("no switch here, so no titles", "Mail · 1", draw(shown = true, DigestSize.NarrowTall).findViewById<TextView>(R.id.digest_row0).text.toString())
        assertEquals("2 in the digest", draw(shown = true, DigestSize.Tiny).findViewById<TextView>(R.id.digest_title).text.toString())
        val root = draw(shown = true, DigestSize.Rows4)
        assertEquals("Digest", root.findViewById<TextView>(R.id.digest_title).text.toString())
        assertEquals("2 in the digest", root.findViewById<TextView>(R.id.digest_summary).text.toString())
        assertEquals("Mail · One", root.findViewById<TextView>(R.id.digest_row0).text.toString())
        assertEquals(android.view.View.VISIBLE, root.findViewById<TextView>(R.id.digest_row1).visibility)
        assertEquals(android.view.View.GONE, root.findViewById<TextView>(R.id.digest_row2).visibility)
    }

    @Test fun STR_11_withoutNotificationAccessItSaysSoInsteadOfAnEmptyDigest() {
        access(false)
        val m = DigestWidget.currentModel(app, emptyList(), now)
        assertTrue(m.needsAccess)
        assertEquals("Needs notification access", m.summary)
    }

    @Test fun STR_11_itWaitsForTheNextReleaseSnoozeOrExpiryAndForNothingWhenNothingIsDue() {
        val held = listOf(n("a", "demo.chat", "Chat", "Hi", 5))
        val p = AppPolicy("demo.chat", DeliveryMode.Digest, listOf(23 * 60 + 59))
        val v = view(held, p)
        assertEquals(v.nextRelease, DigestWidgetLogic.nextChange(v, held, emptyList(), emptyMap(), now))
        assertEquals(now + 1_000, DigestWidgetLogic.nextChange(v, held, emptyList(), mapOf("z" to now + 1_000), now))
        val expires = com.bos.sphere.core.data.Rule("r", packageName = "demo.chat", action = com.bos.sphere.core.data.RuleAction.Hide, minutes = 6)
        assertEquals(now + 60_000, DigestWidgetLogic.nextChange(v, held, listOf(expires), emptyMap(), now))
        assertNull(DigestWidgetLogic.nextChange(view(emptyList()), emptyList(), emptyList(), mapOf("old" to now - 1), now))
    }

    @Test fun STR_11_aBiggerTextNeedsMoreRoomForEachLayout() {
        DigestSize.entries.forEach { assertTrue(it.name, it.key(1.5f).height > it.key(1f).height && it.key(0.85f) == it.key(1f)) }
    }

    @Test fun STR_11_theProviderIsDeclaredForTheHomeScreenAndPaintsPlacedWidgets() {
        val comp = ComponentName(app, DigestWidgetProvider::class.java)
        val info = app.packageManager.getReceiverInfo(comp, android.content.pm.PackageManager.GET_META_DATA)
        assertTrue(info.metaData.containsKey("android.appwidget.provider"))
        val sh = shadowOf(AppWidgetManager.getInstance(app))
        val id = sh.createWidget(DigestWidgetProvider::class.java, R.layout.widget_digest)
        DigestWidgetProvider().onUpdate(app, AppWidgetManager.getInstance(app), intArrayOf(id))
        val v = sh.getViewFor(id)
        assertTrue(v.findViewById<TextView>(R.id.digest_title).text.isNotEmpty())
    }

    @Test fun STR_11_theWidgetOnlyRepaintsWhenWhatItShowsHasChanged() {
        val manager = AppWidgetManager.getInstance(app)
        val sh = shadowOf(manager)
        val id = sh.createWidget(DigestWidgetProvider::class.java, R.layout.widget_digest)
        val ids = intArrayOf(id)
        val items = listOf(n("a", "demo.chat", "Chat", "Hi", 5))
        DigestWidget.update(app, manager, ids, items)
        assertTrue("an unchanged model is not painted again", !DigestWidget.updateIfChanged(app, manager, ids, items))
        // A delivery policy decides whether the item sits in the digest, so changing it changes what the widget shows.
        val p = AppPolicy("demo.chat", DeliveryMode.Digest, listOf(23 * 60 + 59))
        com.bos.sphere.core.data.LaunchpadSettings.setPolicy(p)
        try {
            assertTrue("a changed policy changes the model", DigestWidget.updateIfChanged(app, manager, ids, items))
            assertTrue(!DigestWidget.updateIfChanged(app, manager, ids, items))
            assertTrue("no placed widget means nothing to paint", !DigestWidget.updateIfChanged(app, manager, IntArray(0), items))
        } finally {
            com.bos.sphere.core.data.LaunchpadSettings.setPolicy(AppPolicy("demo.chat"))
        }
    }
}
