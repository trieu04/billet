package vn.devt.billet.feature.share

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareInboxTest {
    @Test
    fun decidesWhatANewImageDoes() {
        assertEquals(ArrivalDecision.Open, decideArrival(DraftState.Idle, false))
        assertEquals(ArrivalDecision.Open, decideArrival(DraftState.Clean, false))
        assertEquals(ArrivalDecision.Replace, decideArrival(DraftState.Clean, true))
        assertEquals(ArrivalDecision.Ask, decideArrival(DraftState.Dirty, true))
        assertEquals(ArrivalDecision.Defer, decideArrival(DraftState.Saving, true))
    }

    @Test
    fun manifestExpiresAndRejectsUnsafeIds() {
        val received = Instant.parse("2026-11-04T00:00:00Z")
        val manifest = Manifest("abc-123", received.toString())
        assertTrue(manifest.valid(received.plusSeconds(24 * 3600 - 1)))
        assertFalse(manifest.valid(received.plusSeconds(24 * 3600)))
        assertFalse(Manifest("../escape", received.toString()).valid(received))
        assertFalse(Manifest("one", "invalid").valid(received))
    }
}
