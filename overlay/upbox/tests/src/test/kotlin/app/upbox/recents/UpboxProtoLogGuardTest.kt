package app.upbox.recents

import app.upbox.recents.model.UpboxProtoLogGuard
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpboxProtoLogGuardTest {
    @Test
    fun guardIsNonThrowingAndTracksInitializedState() {
        assertFalse(UpboxProtoLogGuard.shouldLog(false))
        assertTrue(UpboxProtoLogGuard.shouldLog(true))
    }

    @Test
    fun warningIsEmittedOnlyOnceUntilInitialized() {
        UpboxProtoLogGuard.resetForTests()
        assertTrue(UpboxProtoLogGuard.shouldWarnOnce(false))
        assertFalse(UpboxProtoLogGuard.shouldWarnOnce(false))
        assertFalse(UpboxProtoLogGuard.shouldWarnOnce(true))
        assertTrue(UpboxProtoLogGuard.shouldWarnOnce(false))
    }
}
