package com.reader.app.features.reader.ui

import kotlin.math.exp

internal enum class TurnEvent { START, MOVE, FOLD, COMPLETE, CANCEL }

internal fun interface PageTurnFeedback {
    /** UI thread. Velocity is signed in page widths of progress per second. */
    fun onTurn(event: TurnEvent, progress: Float, velocity: Float, direction: Int)
}

internal fun smoothVelocity(previous: Float, distance: Float, elapsedMs: Long): Float {
    if (elapsedMs <= 0) return previous
    val raw = (distance * 1000f / elapsedMs).coerceIn(-10f, 10f)
    // A time constant keeps the response consistent on 60 and 120 Hz screens.
    return previous + (raw - previous) * (1f - exp(-elapsedMs / 48f))
}

internal class TurnMotion(
    private val direction: Int,
    private val hasFold: Boolean,
    private val feedback: PageTurnFeedback,
    private var lastTime: Long,
) {
    private var progress = 0f
    private var velocity = 0f
    private var nextFold = 1
    private var ended = false

    init {
        feedback.onTurn(TurnEvent.START, 0f, 0f, direction)
    }

    fun sample(value: Float, now: Long) {
        if (ended || now <= lastTime) return
        val p = value.coerceIn(0f, 1f)
        velocity = smoothVelocity(velocity, p - progress, now - lastTime)
        lastTime = now
        progress = p
        // A reversal or a dropped frame must never replay a series of ticks.
        val crossed = (p * 6).toInt().coerceAtMost(5)
        val fold = hasFold && crossed >= nextFold
        if (fold) nextFold = crossed + 1
        feedback.onTurn(if (fold) TurnEvent.FOLD else TurnEvent.MOVE, p, velocity, direction)
    }

    fun end(completed: Boolean) {
        if (ended) return
        ended = true
        feedback.onTurn(if (completed) TurnEvent.COMPLETE else TurnEvent.CANCEL,
            if (completed) 1f else progress, 0f, direction)
    }
}
