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
 * launched as the system HOME app; when a system dialog that runs as an activity (the permission prompt, the "make this
 * your home app" prompt) finishes on top of it and the task comes back to front, the platform can redeliver a plain
 * MAIN/HOME intent to `onNewIntent`, indistinguishable at the Intent level from the user actually pressing Home. The home
 * activity closes Radar (and every overlay) on any such redelivery, so answering a prompt was throwing the user straight
 * back to the grid. Code about to show a system prompt calls [markShowing] and its result callback calls [markReturned];
 * the home activity's `onNewIntent` swallows one HOME-category redelivery that arrives in between or just after.
 *
 * The first version kept the window open for 2 seconds from the moment the prompt was asked for, so anyone who took
 * longer than that to read it was still thrown back. The window now lasts until the prompt has returned.
 */
object SystemPromptGrace {
    /** Longest a prompt can stay up and still count; only there so a result that never comes cannot leave the window open for good. */
    const val MAX_PROMPT_MS = 5 * 60_000L
    /** The redelivered intent and the prompt's result arrive together, in either order. */
    const val AFTER_RETURN_MS = 2_000L

    /** Replaced in tests. */
    @Volatile internal var clock: () -> Long = { android.os.SystemClock.elapsedRealtime() }
    @Volatile private var until = 0L

    fun markShowing() { until = clock() + MAX_PROMPT_MS }

    /** The prompt's result is here. Does nothing when the redelivery has been swallowed already. */
    fun markReturned() { if (clock() < until) until = clock() + AFTER_RETURN_MS }

    /** The prompt could not be shown: a Home press right after is a real one. */
    fun clear() { until = 0L }

    /** One-shot: consumes the window so only the one expected redelivery is swallowed, not a real Home press right after. */
    fun consume(): Boolean {
        val active = clock() < until
        if (active) until = 0L
        return active
    }
}

/**
 * Whether Android answered a permission or role request itself instead of showing its prompt: after two refusals it returns
 * "no" at once, so the button that asked looks dead. A person cannot read and answer a prompt this fast.
 */
object SystemPromptTiming {
    const val NO_DIALOG_MS = 400L
    fun answeredWithoutADialog(granted: Boolean, elapsedMs: Long): Boolean = !granted && elapsedMs < NO_DIALOG_MS
}
