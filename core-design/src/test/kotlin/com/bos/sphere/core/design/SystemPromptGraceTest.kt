package com.bos.sphere.core.design

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** CFG-07: answering a system prompt must not count as pressing Home, however long the person takes to answer it. */
class SystemPromptGraceTest {
    private var now = 1_000_000L
    private val real = SystemPromptGrace.clock

    @Before fun setUp() { SystemPromptGrace.clock = { now }; SystemPromptGrace.clear() }
    @After fun tearDown() { SystemPromptGrace.clear(); SystemPromptGrace.clock = real }

    @Test fun CFG_07_aPromptReadForHalfAMinuteStillDoesNotCountAsHome() {
        SystemPromptGrace.markShowing()
        now += 30_000
        SystemPromptGrace.markReturned()
        now += 200
        assertTrue(SystemPromptGrace.consume())
        assertFalse("only the one redelivery is swallowed; the next Home is real", SystemPromptGrace.consume())
    }

    @Test fun CFG_07_theRedeliveryMayArriveBeforeTheResult() {
        SystemPromptGrace.markShowing()
        now += 30_000
        assertTrue(SystemPromptGrace.consume())
        SystemPromptGrace.markReturned()
        now += 200
        assertFalse("the result does not open a second window", SystemPromptGrace.consume())
    }

    @Test fun CFG_07_aHomePressWellAfterTheAnswerIsReal() {
        SystemPromptGrace.markShowing()
        now += 5_000
        SystemPromptGrace.markReturned()
        now += SystemPromptGrace.AFTER_RETURN_MS + 1
        assertFalse(SystemPromptGrace.consume())
    }

    @Test fun CFG_07_withNoPromptOrOneThatCouldNotOpenHomeIsReal() {
        assertFalse(SystemPromptGrace.consume())
        SystemPromptGrace.markShowing()
        SystemPromptGrace.clear()
        assertFalse(SystemPromptGrace.consume())
        SystemPromptGrace.markShowing()
        now += SystemPromptGrace.MAX_PROMPT_MS + 1
        assertFalse("a result that never came does not leave the window open for good", SystemPromptGrace.consume())
    }

    @Test fun CFG_07_onlyAnInstantNoMeansAndroidAskedNobody() {
        assertTrue(SystemPromptTiming.answeredWithoutADialog(granted = false, elapsedMs = 30))
        assertFalse("a person said no", SystemPromptTiming.answeredWithoutADialog(granted = false, elapsedMs = 1_500))
        assertFalse(SystemPromptTiming.answeredWithoutADialog(granted = true, elapsedMs = 30))
    }
}
