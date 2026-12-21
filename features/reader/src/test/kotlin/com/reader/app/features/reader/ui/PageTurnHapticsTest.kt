package com.reader.app.features.reader.ui

import org.junit.Assert.*
import org.junit.Test

class PageTurnHapticsTest {
    @Test fun defaultsAndVelocityThreshold() {
        assertTrue(PaperSettings().haptics)
        assertEquals(Tick.SOFT, foldStrength(1.49f))
        assertEquals(Tick.LIGHT, foldStrength(-1.5f))
    }

    @Test fun foldsAreThrottledAndCancelIsSilent() {
        val gate = TickGate()
        assertEquals(Tick.LIGHT, gate.tick(TurnEvent.START, 0f, 0))
        assertNull(gate.tick(TurnEvent.FOLD, 1f, 99))
        assertEquals(Tick.SOFT, gate.tick(TurnEvent.FOLD, 1f, 100))
        assertNull(gate.tick(TurnEvent.FOLD, 4f, 150))
        assertNull(gate.tick(TurnEvent.CANCEL, 0f, 200))
        assertNull(gate.tick(TurnEvent.MOVE, 4f, 300))
        assertEquals(Tick.FIRM, gate.tick(TurnEvent.COMPLETE, 0f, 350))
    }
}
