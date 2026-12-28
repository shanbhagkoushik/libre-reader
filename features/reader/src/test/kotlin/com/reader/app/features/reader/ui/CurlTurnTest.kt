package com.reader.app.features.reader.ui

import com.reader.app.features.reader.ui.CurlTurn.Action
import com.reader.app.features.reader.ui.CurlTurn.Phase
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurlTurnTest {
    @Test
    fun lostSurfaceRestoresUncommittedDragOnly() {
        for (loading in listOf(true, false)) {
            val turn = CurlTurn(1, true)
            show(turn)
            if (loading) {
                assertEquals(Action.NONE, turn.unavailable())
                assertEquals(Action.NONE, turn.release(true))
                assertEquals(Action.RESTORE, turn.destinationPresented())
            } else {
                assertEquals(Action.DRAG, turn.destinationPresented())
                assertEquals(Action.RESTORE, turn.unavailable())
            }
            assertEquals(Action.FINISH, turn.restored())
        }
        val committed = CurlTurn(1, false)
        show(committed)
        committed.destinationPresented()
        committed.queueNext(1, 0.9f)
        assertEquals(Action.FINISH, committed.unavailable())
        assertNull(committed.takeNext())
    }

    @Test
    fun failedRenderReleasesOverlayAndIgnoresLatePresentation() {
        val turn = CurlTurn(1, false)
        show(turn)
        assertEquals(Action.CLEAR, turn.renderFailed())
        assertEquals(Action.NONE, turn.destinationPresented())
        assertEquals(Action.FINISH, turn.cleared())
    }

    @Test
    fun responseTracksTimeAndFlicksSettleFaster() {
        for (hz in listOf(60, 90, 120)) {
            var p = 0f
            repeat(hz / 10) { p += (1f - p) * curlResponse(1f / hz) }
            assertEquals(curlResponse(0.1f), p, 0.00001f)
        }
        assertTrue(settleMillis(.6f, 4f, false) < settleMillis(.6f, 0f, false))
        assertEquals(1f, snapshotScale(1080, 2400, false), 0f)
        assertTrue(snapshotScale(1440, 3200, true) <= .5f)
    }

    @Test
    fun cornerBendsMirrorAndReleaseNeverOvershoots() {
        assertTrue(curlRadius(5f) < curlRadius(0f))
        val fold = SheetFold()
        for (y in listOf(.02f, .5f, .98f)) for (aspect in listOf(.45f, 1.6f)) {
            val targetY = .7f * y + .15f
            fold.solve(.92f, y, .54f, targetY, aspect, .115f, .4f, 1f, 1f)
            val distance = 2 * (.92f * fold.nx + y / aspect * fold.ny - fold.axis) -
                PI.toFloat() * fold.radius
            assertEquals(.54f, .92f - distance * fold.nx, .00001f)
            assertEquals(targetY, y - distance * fold.ny * aspect, .00001f)
        }
        for (hz in listOf(60, 90, 120)) {
            val spring = PaperSpring()
            repeat(hz / 10) { spring.advance(1f, 30f, 1f / hz) }
            assertEquals(.8008517f, spring.position, .00001f)
        }
    }

    @Test
    fun followUpSwipeDuringCaptureRunsOnceAfterClear() {
        assertEquals(1, followUpTurn(400f, -190f, 20f, 1000f, 10f, 180))
        assertEquals(-1, followUpTurn(800f, 75f, 5f, 1000f, 10f, 80))
        assertEquals(0, followUpTurn(800f, 75f, 120f, 1000f, 10f, 80))
        assertEquals(0, followUpTurn(500f, 2f, 1f, 1000f, 10f, 80))
        val turn = CurlTurn(1, false)
        turn.queueNext(1, 0f, true)
        turn.queueNext(-1, 0f, true)
        show(turn)
        turn.destinationPresented()
        turn.settled()
        turn.cleared()
        assertEquals(1, turn.takeNext())
        assertEquals(-1, turn.takeNext())
        assertNull(turn.takeNext())
    }

    @Test
    fun overlapHandsOffOnlyAfterTheDestinationIsReady() {
        val first = CurlTurn(1, false)
        first.queueNext(1, 0f, true)
        first.queueNext(-1, 0f, true)
        show(first)
        assertNull(first.takeNext())
        assertEquals(Action.COMPLETE, first.destinationPresented())
        val second = CurlTurn(checkNotNull(first.takeNext()), false)
        first.transferPending(second)
        show(second)
        assertEquals(Action.CLEAR, first.settled())
        assertEquals(Action.FINISH, first.cleared())
        assertEquals(Phase.DESTINATION, second.phase)
        second.destinationPresented()
        assertEquals(-1, second.takeNext())
        val cancelled = CurlTurn(1, true)
        show(cancelled)
        cancelled.destinationPresented()
        cancelled.release(false)
        assertTrue(!cancelled.canOverlap)
    }

    private fun show(turn: CurlTurn) {
        assertEquals(Action.SHOW, turn.captured())
        assertEquals(Phase.FIRST_FRAME, turn.phase)
        assertEquals(Action.NONE, turn.destinationPresented())
        assertEquals(Action.ADVANCE, turn.firstFramePresented())
        assertEquals(Action.NONE, turn.firstFramePresented())
        assertEquals(Phase.DESTINATION, turn.phase)
    }

    @Test
    fun normalDragWaitsForDestinationThenSettlesOnce() {
        val turn = CurlTurn(1, interactive = true)
        show(turn)
        assertEquals(Action.DRAG, turn.destinationPresented())
        assertEquals(Action.COMPLETE, turn.release(true))
        assertEquals(Action.NONE, turn.release(false))
        assertEquals(Action.CLEAR, turn.settled())
        assertEquals(Action.FINISH, turn.cleared())
        assertEquals(Phase.DONE, turn.phase)
    }

    @Test
    fun cancelHoldsOverlayUntilOriginalPageIsPresented() {
        val turn = CurlTurn(-1, interactive = true)
        show(turn)
        assertEquals(Action.DRAG, turn.destinationPresented())
        assertEquals(Action.CANCEL, turn.release(false))
        assertEquals(Action.RESTORE, turn.settled())
        assertEquals(Action.NONE, turn.cleared())
        assertEquals(Phase.RESTORING, turn.phase)
        assertEquals(Action.CLEAR, turn.restored())
        assertEquals(Action.FINISH, turn.cleared())
    }

    @Test
    fun releaseImmediatelyAfterCapturePreservesFirstFrameCallback() {
        val turn = CurlTurn(1, interactive = true)
        assertEquals(Action.SHOW, turn.captured())
        assertEquals(Action.NONE, turn.release(true))
        assertEquals(Action.ADVANCE, turn.firstFramePresented())
        assertEquals(Action.COMPLETE, turn.destinationPresented())
        assertEquals(Action.CLEAR, turn.settled())
        assertEquals(Action.FINISH, turn.cleared())
    }

    @Test
    fun cancelBeforeAdvanceNeverRestoresAnUnchangedReader() {
        val early = CurlTurn(1, interactive = true)
        assertEquals(Action.NONE, early.release(false))
        assertEquals(Action.FINISH, early.captured())

        val queued = CurlTurn(1, interactive = true)
        assertEquals(Action.SHOW, queued.captured())
        assertEquals(Action.NONE, queued.release(false))
        assertEquals(Action.CLEAR, queued.firstFramePresented())
        assertEquals(Action.FINISH, queued.cleared())
    }

    @Test
    fun cancelWhileDestinationIsLoadingWaitsBeforeRestoring() {
        val turn = CurlTurn(1, interactive = true)
        show(turn)
        assertEquals(Action.NONE, turn.release(false))
        assertEquals(Action.CANCEL, turn.destinationPresented())
        assertEquals(Action.RESTORE, turn.settled())
        assertEquals(Action.CLEAR, turn.restored())
    }

    @Test
    fun twoFastTurnsCaptureInOrderAndIgnoreStaleCallbacks() {
        val first = CurlTurn(1, interactive = false)
        show(first)
        assertEquals(Action.COMPLETE, first.destinationPresented())
        first.queueNext(-1, 0.64f)
        first.queueNext(1, 0.65f)
        first.queueNext(-1, 0.64f)
        assertEquals(Action.CLEAR, first.settled())
        assertNull(first.takeNext())
        assertEquals(Action.FINISH, first.cleared())
        val next = CurlTurn(checkNotNull(first.takeNext()), interactive = false)
        assertEquals(1, next.delta)
        assertNull(first.takeNext())
        assertEquals(Action.NONE, first.settled())
        assertEquals(Action.NONE, first.firstFramePresented())
        show(next)
        assertEquals(Action.COMPLETE, next.destinationPresented())
        assertEquals(Action.CLEAR, next.settled())
        assertEquals(Action.FINISH, next.cleared())
    }

    @Test
    fun earlyFlickAndUnavailableSurfaceRespectReleaseDecision() {
        val flick = CurlTurn(1, interactive = true)
        assertEquals(Action.NONE, flick.release(true))
        assertTrue(flick.playFullAnimation)
        show(flick)
        assertEquals(Action.COMPLETE, flick.destinationPresented())
        for (complete in listOf(true, false)) {
            val turn = CurlTurn(1, interactive = true)
            turn.captured()
            assertEquals(Action.NONE, turn.unavailable())
            assertEquals(if (complete) Action.DIRECT else Action.FINISH, turn.release(complete))
        }
    }

    @Test
    fun projectedEdgeIsContinuousWhenFreeEdgeReachesCrest() {
        val radius = 0.115f
        val axis = 1f - PI.toFloat() * radius / 2f
        val crest = axis + radius
        for (offset in listOf(-0.0001f, 0f, 0.0001f)) {
            assertEquals(crest + offset, computePageCurlRightmostEdgeX(axis + offset), 0.000001f)
        }
        assertEquals(1f, computePageCurlCylinderAxis(-0.1f), 0.000001f)
        assertEquals(-0.045f, computePageCurlRightmostEdgeX(computePageCurlCylinderAxis(1.1f)), 0.000001f)
    }
}
