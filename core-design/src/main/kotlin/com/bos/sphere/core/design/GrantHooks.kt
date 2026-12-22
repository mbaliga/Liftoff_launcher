package com.bos.sphere.core.design

/**
 * CFG-07: lets any feature module ask for a grant without depending on the module that draws the explanation.
 * A feature calls [ask] when the user first touches it; the home installs [interceptor] to show the one-screen
 * explanation and only then runs [proceed] (the system settings page or permission prompt). With no interceptor
 * installed (tests, headless tools) [proceed] runs at once, so nothing is blocked.
 */
object GrantHooks {
    @Volatile var interceptor: ((GrantKind, () -> Unit) -> Unit)? = null

    fun ask(kind: GrantKind, proceed: () -> Unit) {
        val i = interceptor
        if (i == null) proceed() else i(kind, proceed)
    }
}

/**
 * Wave 92 (owner: "the mic permission screen fails and throws me back every time"): the home activity is a singleTask
 * launched as the system HOME app; when a system permission dialog (`GrantPermissionsActivity`) finishes on top of it and
 * the task comes back to front, the platform can redeliver a plain MAIN/HOME intent to `onNewIntent`, indistinguishable
 * at the Intent level from the user actually pressing Home. The home activity closes Radar (and every overlay) on any such
 * redelivery, so answering a permission prompt was throwing the user straight back to the grid. Code about to show a
 * system permission dialog marks a short grace window here; the home activity's `onNewIntent` swallows one HOME-category
 * redelivery that arrives inside it, rather than treating it as a real Home press.
 */
object SystemPromptGrace {
    @Volatile private var until = 0L

    fun markShowing(windowMs: Long = 2_000L) { until = android.os.SystemClock.elapsedRealtime() + windowMs }

    /** One-shot: consumes the window so only the one expected redelivery is swallowed, not a real Home press right after. */
    fun consume(): Boolean {
        val active = android.os.SystemClock.elapsedRealtime() < until
        if (active) until = 0L
        return active
    }
}
