package com.bos.sphere.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.bos.sphere.core.data.CornerActionId
import com.bos.sphere.core.data.HubNotification
import com.bos.sphere.core.data.LaunchpadSettings
import com.bos.sphere.core.data.LaunchpadView
import com.bos.sphere.core.data.LaunchpadViewBuilder
import com.bos.sphere.core.data.NotificationProvider
import com.bos.sphere.core.data.Rule
import com.bos.sphere.core.data.SphereNotificationListener
import com.bos.sphere.core.data.StateSchema
import com.bos.sphere.core.data.TolerantPrefs
import com.bos.sphere.core.design.L10n
import com.bos.sphere.feature.launchpad.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the widget shows, with no Android types so it is unit-tested. [rows] carry titles and are drawn only after "Show"; [apps] name the app and a count. */
data class DigestWidgetModel(val title: String, val summary: String, val rows: List<String>, val apps: List<String> = emptyList(), val needsAccess: Boolean = false)

object DigestWidgetLogic {
    const val MAX_ROWS = 8
    const val EMPTY = "Nothing in the digest"
    const val NO_ACCESS = "Needs notification access"

    /**
     * The released digest (newest first), then a line saying how many are still held and when they arrive.
     * The title and rows come from the same [LaunchpadView] the Launchpad list uses, so rules and snoozes apply.
     */
    fun model(view: LaunchpadView, now: Long, zone: ZoneId, digestLabel: String = "Digest", access: Boolean = true, t: (String, Array<out Any?>) -> String = { k, a -> String.format(k, *a) }): DigestWidgetModel {
        if (!access) return DigestWidgetModel(digestLabel, t(NO_ACCESS, emptyArray()), emptyList(), needsAccess = true)
        val digest = view.sections.firstOrNull { it.key == LaunchpadView.DIGEST_KEY }?.items.orEmpty()
        val rows = digest.take(MAX_ROWS).map(::rowText)
        val held = view.held.size
        val summary = when {
            held > 0 -> t("%d held for the digest at %s", arrayOf(held, timeText(view.nextRelease ?: now, zone)))
            digest.isEmpty() -> t(EMPTY, emptyArray())
            else -> t("%d in the digest", arrayOf(digest.size))
        }
        val apps = digest.groupBy { it.appLabel.ifBlank { it.source } }.map { (app, list) -> "$app · ${list.size}" }.take(MAX_ROWS)
        return DigestWidgetModel(digestLabel, summary, rows, apps)
    }

    fun rowText(n: HubNotification): String {
        val app = n.appLabel.ifBlank { n.source }
        val what = n.title.ifBlank { n.summary }
        return if (app.isBlank()) what else if (what.isBlank()) app else "$app · $what"
    }

    fun timeText(epochMs: Long, zone: ZoneId): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** When the widget next changes with no event to announce it: a digest is released, a snooze ends or an expiry rule runs out. Null: nothing is due. */
    fun nextChange(view: LaunchpadView, items: List<HubNotification>, rules: List<Rule>, snoozedUntil: Map<String, Long>, now: Long): Long? {
        val expiry = rules.filter { it.minutes > 0 }.flatMap { r -> items.filter(r::matches).map { it.timestamp + r.minutes * 60_000L } }
        return (listOfNotNull(view.nextRelease) + snoozedUntil.values + expiry).filter { it > now }.minOrNull()
    }
}

/** One size of the widget: its smallest width and height in dp, and how much of the height is text (it grows with the font scale). */
internal enum class DigestSize(val layout: Int, val width: Float, val height: Float, val text: Float, val rows: Int) {
    /** The summary alone, sized to fit. */
    Tiny(R.layout.widget_digest_tiny, 100f, 40f, 32f, 0),
    /** Title and summary: one wide row, or two columns. */
    Wide(R.layout.widget_digest_small, 230f, 44f, 35f, 0),
    Narrow(R.layout.widget_digest_small, 100f, 76f, 67f, 0),
    /** Two columns with room: apps and counts, never titles, since there is no room for the switch. */
    NarrowTall(R.layout.widget_digest_narrow, 100f, 154f, 121f, 3),
    Rows2(R.layout.widget_digest, 230f, 112f, 46f, 2),
    Rows4(R.layout.widget_digest, 230f, 156f, 82f, 4),
    Rows8(R.layout.widget_digest, 230f, 244f, 154f, 8),
    ;

    fun key(fontScale: Float) = SizeF(width, height + text * (fontScale - 1f).coerceAtLeast(0f))
}

/** STR-11: builds the widget's RemoteViews and keeps the placed widgets current while the process lives. */
object DigestWidget {
    private val rowIds = intArrayOf(R.id.digest_row0, R.id.digest_row1, R.id.digest_row2, R.id.digest_row3, R.id.digest_row4, R.id.digest_row5, R.id.digest_row6, R.id.digest_row7)
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Every size, for the launcher to pick from without waking Liftoff. [shown]: this widget's switch, titles or only apps and counts. */
    fun views(context: Context, model: DigestWidgetModel, widgetId: Int, shown: Boolean): RemoteViews =
        RemoteViews(DigestSize.entries.associate { it.key(context.resources.configuration.fontScale) to views(context, model, widgetId, shown, it) })

    internal fun views(context: Context, model: DigestWidgetModel, widgetId: Int, shown: Boolean, size: DigestSize): RemoteViews = RemoteViews(context.packageName, size.layout).apply {
        if (size == DigestSize.Tiny) setTextViewText(R.id.digest_title, model.summary)
        else {
            setTextViewText(R.id.digest_title, model.title)
            setTextViewText(R.id.digest_summary, model.summary)
        }
        val titles = shown && size.layout == R.layout.widget_digest
        val lines = if (titles) model.rows else model.apps
        if (size.rows > 0) rowIds.take(if (size == DigestSize.NarrowTall) 3 else rowIds.size).forEachIndexed { i, id ->
            val text = lines.getOrNull(i)?.takeIf { i < size.rows }
            setTextViewText(id, text ?: "")
            setViewVisibility(id, if (text == null) View.GONE else View.VISIBLE)
        }
        if (size.layout == R.layout.widget_digest) {
            setViewVisibility(R.id.digest_switch, if (model.rows.isEmpty()) View.GONE else View.VISIBLE)
            setTextViewText(R.id.digest_switch, L10n.tr(if (shown) "Hide" else "Show"))
            setOnClickPendingIntent(R.id.digest_switch, DigestWidgetProvider.switchIntent(context, widgetId, !shown))
        }
        setContentDescription(R.id.digest_root, "${model.title}. ${model.summary}")
        open(context, model)?.let { setOnClickPendingIntent(R.id.digest_root, it) }
    }

    /** Opens Comms (the launcher's own action extra), or the notification access setting while access is off. No content in the intent. */
    private fun open(context: Context, model: DigestWidgetModel): PendingIntent? {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        if (model.needsAccess) return PendingIntent.getActivity(context, 1, SphereNotificationListener.notificationAccessIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("com.bos.sphere.extra.ACTION", CornerActionId.Notifications.name)
        return PendingIntent.getActivity(context, 0, launch, flags)
    }

    private fun view(context: Context, items: List<HubNotification>, now: Long, zone: ZoneId): LaunchpadView {
        LaunchpadSettings.init(context)
        com.bos.sphere.core.data.GroupsSettings.init(context)
        // STR-13: a Priority group's notifications bypass the digest here too, so the widget agrees with Launchpad.
        val groups = com.bos.sphere.core.data.GroupsSettings.snapshot()
        val resolver = if (groups.groups.isEmpty()) null else com.bos.sphere.core.data.GroupResolver(groups, ContactsRuntime.peek(), zone)
        return LaunchpadViewBuilder.build(
            items, LaunchpadSettings.rules.value, LaunchpadSettings.prefs.value, LaunchpadSettings.policies.value,
            LaunchpadSettings.snoozed.value, now, zone, digestLabel = L10n.tr("Digest"), grouping = resolver,
        )
    }

    fun currentModel(context: Context, items: List<HubNotification>, now: Long = System.currentTimeMillis()): DigestWidgetModel {
        val zone = ZoneId.systemDefault()
        return DigestWidgetLogic.model(view(context, items, now, zone), now, zone, L10n.tr("Digest"), SphereNotificationListener.isEnabled(context)) { k, a -> L10n.tr(k, *a) }
    }

    internal fun launchIo(block: suspend () -> Unit) { scope.launch { block() } }

    fun ids(context: Context, manager: AppWidgetManager = AppWidgetManager.getInstance(context)): IntArray =
        manager.getAppWidgetIds(ComponentName(context, DigestWidgetProvider::class.java))

    /** Whether this widget shows titles. Off until the user presses Show on it: a home screen is public. */
    private fun prefs(context: Context) = TolerantPrefs.of(context.applicationContext, StateSchema.HOME_WIDGETS_FILE)
    fun shown(context: Context, id: Int): Boolean = prefs(context).getBoolean("digest.$id", false)
    internal fun setShown(context: Context, id: Int, shown: Boolean) = prefs(context).edit().putBoolean("digest.$id", shown).apply()
    internal fun forget(context: Context, ids: IntArray) = prefs(context).edit().apply { ids.forEach { remove("digest.$it") } }.apply()

    @Volatile private var lastPainted: DigestWidgetModel? = null
    @Volatile private var lastFontScale = 0f

    private fun paint(context: Context, manager: AppWidgetManager, ids: IntArray, model: DigestWidgetModel) {
        ids.forEach { id -> manager.updateAppWidget(id, views(context, model, id, shown(context, id))) }
        lastPainted = model
        lastFontScale = context.resources.configuration.fontScale
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray, items: List<HubNotification>) {
        if (ids.isNotEmpty()) paint(context, manager, ids, currentModel(context, items))
    }

    /** Repaints only when what the widget shows has changed (or the text size, which decides the layouts); returns whether it did. */
    fun updateIfChanged(context: Context, manager: AppWidgetManager, ids: IntArray, items: List<HubNotification>, now: Long = System.currentTimeMillis()): Boolean {
        if (ids.isEmpty()) return false
        val model = currentModel(context, items, now)
        if (model == lastPainted && lastFontScale == context.resources.configuration.fontScale) return false
        paint(context, manager, ids, model)
        return true
    }

    /** From the process start: [start] when a widget is placed. Off the main thread. */
    fun startIfPlaced(context: Context) {
        val app = context.applicationContext
        launchIo { if (runCatching { ids(app).isNotEmpty() }.getOrDefault(false)) start(app) }
    }

    /**
     * Follows the notification feed and the rules; call from anything that runs while the app does. Safe to call repeatedly.
     * A digest is released at a clock time with no event to announce it, so while one is due (and a widget is placed) this
     * waits for that time, looking at the clock once a minute because a plain wait stands still while the phone sleeps. Nothing due: no ticking.
     */
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        LaunchpadSettings.init(app)
        job = scope.launch {
            combine(
                NotificationProvider.notifications, LaunchpadSettings.rules, LaunchpadSettings.prefs,
                LaunchpadSettings.policies, LaunchpadSettings.snoozed, NotificationProvider.active, // null to a list: access was just granted
            ) { values -> @Suppress("UNCHECKED_CAST") (values[0] as List<HubNotification>) }
                .collectLatest { items ->
                    delay(400) // bursts become one paint
                    val m = AppWidgetManager.getInstance(app)
                    while (true) {
                        val placed = ids(app, m)
                        if (placed.isEmpty()) break
                        val now = System.currentTimeMillis()
                        updateIfChanged(app, m, placed, items, now)
                        val due = DigestWidgetLogic.nextChange(view(app, items, now, ZoneId.systemDefault()), items, LaunchpadSettings.rules.value, LaunchpadSettings.snoozed.value, now) ?: break
                        while (System.currentTimeMillis() < due) delay((due - System.currentTimeMillis()).coerceIn(1L, 60_000L))
                    }
                }
        }
    }
}

class DigestWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) { val app = context.applicationContext; DigestWidget.launchIo { DigestWidget.start(app) } }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) = DigestWidget.forget(context, appWidgetIds)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SHOW -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id !in DigestWidget.ids(context)) return
                DigestWidget.setShown(context, id, intent.getBooleanExtra(EXTRA_SHOWN, false))
                onUpdate(context, AppWidgetManager.getInstance(context), intArrayOf(id))
            }
            // The release time is printed in the phone's zone, clock style and language.
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED ->
                onUpdate(context, AppWidgetManager.getInstance(context), DigestWidget.ids(context))
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // First paint off the main thread (settings read from disk); the collector refreshes it afterwards.
        val pending = runCatching { goAsync() }.getOrNull()
        val app = context.applicationContext
        val paint = {
            DigestWidget.start(app)
            DigestWidget.update(app, appWidgetManager, appWidgetIds, NotificationProviderSnapshot.items())
        }
        if (pending == null) paint() // not delivered by a broadcast (direct call): paint inline
        else DigestWidget.launchIo { try { paint() } finally { pending.finish() } }
    }

    internal companion object {
        private const val ACTION_SHOW = "com.bos.sphere.digest.SHOW"
        private const val EXTRA_SHOWN = "shown"

        /** The widget's Show / Hide switch: this receiver (not exported), one intent per widget. */
        fun switchIntent(context: Context, widgetId: Int, shown: Boolean): PendingIntent = PendingIntent.getBroadcast(
            context, widgetId,
            Intent(context, DigestWidgetProvider::class.java).setAction(ACTION_SHOW).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId).putExtra(EXTRA_SHOWN, shown),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** The latest feed value for one-shot reads (the provider's first paint). */
internal object NotificationProviderSnapshot {
    fun items(): List<HubNotification> = NotificationProvider.snapshot
}
