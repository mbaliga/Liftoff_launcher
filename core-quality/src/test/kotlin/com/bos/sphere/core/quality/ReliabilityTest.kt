package com.bos.sphere.core.quality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReliabilityTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun NFR_09_crashFreeRateFromLocalLedger() {
        val ledger = List(1000) { "S" } + "C" + "C"
        assertEquals(99.8, CrashFreeLedger.crashFreePercent(ledger), 1e-9)
        assertEquals(100.0, CrashFreeLedger.crashFreePercent(emptyList()), 0.0)
        assertEquals(99.8, CrashFreeLedger.TARGET_PERCENT, 0.0)
    }

    @Test fun NFR_09_recordingACrashCountsAgainstTheSession() {
        val r = CrashFreeLedger(tmp.newFolder("c"))
        repeat(4) { r.sessionStarted() }
        r.crashed()
        assertEquals(75.0, r.crashFreePercent(), 1e-9)
    }

    @Test fun NFR_09_ledgerLineShowsPercentAndTarget() {
        assertEquals("99.50% of recorded sessions ended without a crash (target 99.8%)", CrashFreeLedger.line(99.5))
    }

    @Test fun NFR_10_soakScriptRunsTwoHoursAndChecksForAnr() {
        val s = Repo.file("tools/soak.sh").readText()
        assertTrue(s.contains("7200"))
        assertTrue(s.contains("ANR"))
        assertTrue(s.contains("adb"))
    }

    @Test fun NFR_09_crashReportingNeverUsesTheNetwork() {
        val src = Repo.file("core-quality/src/main/kotlin/com/bos/sphere/core/quality/CrashFreeLedger.kt").readText()
        listOf("java.net", "okhttp", "HttpURLConnection", "URL(").forEach { assertTrue(it, !src.contains(it)) }
    }

    /**
     * Regression: sessionStarted() used to run on an unjoined background thread while the crash handler was
     * installed right after, so a crash in the window before "S" landed on disk was counted with no matching
     * session recorded for it (first launch: sessions.txt = ["C"], read as 0 sessions -> 100% crash-free, hiding
     * the crash; it then showed up against the next, healthy launch). The session thread must be joined before
     * the handler that can record a crash is installed.
     */
    @Test fun NFR_09_theSessionStartIsJoinedBeforeTheCrashHandlerIsInstalled() {
        val app = Repo.file("app/src/main/kotlin/com/bos/sphere/LiftoffApplication.kt").readText()
        val start = app.indexOf("fun wireCrashFreeLedger(")
        assertTrue("wireCrashFreeLedger exists", start >= 0)
        val fn = app.substring(start, app.indexOf("\n    }", start))
        val joinIndex = fn.indexOf("join()")
        val installIndex = fn.indexOf("CrashFreeLedger.install(")
        assertTrue("the session-start thread is joined", joinIndex >= 0)
        assertTrue("the crash handler is installed", installIndex >= 0)
        assertTrue("session start must be durably written before the crash handler can record against it", joinIndex < installIndex)
    }
}
