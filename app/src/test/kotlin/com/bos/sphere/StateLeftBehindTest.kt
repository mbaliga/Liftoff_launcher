package com.bos.sphere

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** testFlake: a state write no one announced must not reach the next test, where it would keep a Compose rule waiting for a minute. */
@RunWith(RobolectricTestRunner::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@Config(sdk = [34])
class StateLeftBehindTest {
    @Test fun a_aTestLeavesAWritePending() {
        LEFT.intValue++
        assertTrue(Snapshot.current.hasPendingChanges())
    }

    @Test fun b_theNextTestStartsWithNothingPending() = assertFalse(Snapshot.current.hasPendingChanges())

    private companion object { val LEFT = mutableIntStateOf(0) }
}
