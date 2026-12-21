package com.reader.app.features.reader.ui

import org.junit.Assert.*
import org.junit.Test

class TurnMotionTest {
    @Test fun smoothingIsTimeBasedAndDecaysAtRest() {
        val once = smoothVelocity(0f, .032f, 32)
        val twice = smoothVelocity(smoothVelocity(0f, .016f, 16), .016f, 16)
        assertEquals(once, twice, .0001f)
        assertTrue(once > 0f && once < 1f)
        assertEquals(once, smoothVelocity(once, 1f, 0), 0f)
        assertTrue(smoothVelocity(once, 0f, 300) < .002f)
        assertTrue(smoothVelocity(0f, -.1f, 32) < 0)
    }

    @Test fun foldCrossingsAreNotReplayedOrBatched() {
        val events = mutableListOf<TurnEvent>()
        val motion = TurnMotion(-1, true, PageTurnFeedback { event, _, _, direction ->
            assertEquals(-1, direction)
            events.add(event)
        }, 0)
        listOf(.16f, .17f, .1f, .18f, .85f).forEachIndexed { i, p -> motion.sample(p, 16L * (i + 1)) }
        motion.end(false)
        motion.end(true)
        assertEquals(listOf(TurnEvent.START, TurnEvent.MOVE, TurnEvent.FOLD, TurnEvent.MOVE,
            TurnEvent.MOVE, TurnEvent.FOLD, TurnEvent.CANCEL), events)
    }
}
