package com.reader.app.features.reader.ui

/** One UI-thread turn. Late callbacks from a previous turn cannot advance this one. */
internal class CurlTurn(val delta: Int, val interactive: Boolean) {
    enum class Phase { CAPTURING, FIRST_FRAME, DESTINATION, DRAGGING, SETTLING, RESTORING, CLEARING, DIRECT, DONE }
    enum class Action { NONE, SHOW, ADVANCE, DRAG, COMPLETE, CANCEL, RESTORE, CLEAR, FINISH, DIRECT }

    var phase = Phase.CAPTURING
        private set
    private var decision: Boolean? = if (interactive) null else true
    private var surfaceLost = false
    private var queuedDelta: Int? = null
    var playFullAnimation = !interactive
        private set

    fun queueNext(delta: Int, progress: Float) {
        if (phase == Phase.SETTLING && progress >= 0.65f) queuedDelta = delta
    }

    fun takeNext(): Int? {
        if (phase != Phase.DONE) return null
        return queuedDelta.also { queuedDelta = null }
    }

    private fun enter(next: Phase, action: Action): Action {
        phase = next
        return action
    }

    fun captured(): Action = when {
        phase != Phase.CAPTURING -> Action.NONE
        decision == false -> enter(Phase.DONE, Action.FINISH)
        else -> enter(Phase.FIRST_FRAME, Action.SHOW)
    }

    fun firstFramePresented(): Action = when {
        phase != Phase.FIRST_FRAME -> Action.NONE
        decision == false -> enter(Phase.CLEARING, Action.CLEAR)
        else -> enter(Phase.DESTINATION, Action.ADVANCE)
    }

    fun destinationPresented(): Action = when {
        phase != Phase.DESTINATION -> Action.NONE
        surfaceLost -> finishWithoutSurface()
        decision == null -> enter(Phase.DRAGGING, Action.DRAG)
        else -> settle()
    }

    fun release(complete: Boolean): Action {
        if (decision != null || phase == Phase.DONE) return Action.NONE
        decision = complete
        if (phase == Phase.CAPTURING && complete) playFullAnimation = true
        if (phase == Phase.DIRECT) return enter(Phase.DONE, if (complete) Action.DIRECT else Action.FINISH)
        return if (phase == Phase.DRAGGING) settle() else Action.NONE
    }

    private fun settle() = enter(Phase.SETTLING, if (decision == true) Action.COMPLETE else Action.CANCEL)

    fun settled(): Action = when {
        phase != Phase.SETTLING -> Action.NONE
        decision == false -> enter(Phase.RESTORING, Action.RESTORE)
        else -> enter(Phase.CLEARING, Action.CLEAR)
    }

    fun restored(): Action = when {
        phase != Phase.RESTORING -> Action.NONE
        surfaceLost -> enter(Phase.DONE, Action.FINISH)
        else -> enter(Phase.CLEARING, Action.CLEAR)
    }

    fun cleared(): Action = if (phase == Phase.CLEARING) enter(Phase.DONE, Action.FINISH) else Action.NONE

    private fun finishWithoutSurface() = if (decision != true) {
        enter(Phase.RESTORING, Action.RESTORE)
    } else {
        enter(Phase.DONE, Action.FINISH)
    }

    fun renderFailed(): Action = when {
        phase != Phase.DESTINATION && phase != Phase.RESTORING -> Action.NONE
        surfaceLost -> enter(Phase.DONE, Action.FINISH)
        else -> enter(Phase.CLEARING, Action.CLEAR)
    }

    fun unavailable(): Action {
        surfaceLost = true
        // The destination was shown speculatively. Losing the surface ends
        // an unfinished gesture, even if its destination is still loading.
        if (phase == Phase.DESTINATION && decision == null) decision = false
        queuedDelta = null
        return when (phase) {
            Phase.FIRST_FRAME -> when (decision) {
                null -> enter(Phase.DIRECT, Action.NONE)
                true -> enter(Phase.DONE, Action.DIRECT)
                false -> enter(Phase.DONE, Action.FINISH)
            }
            Phase.DRAGGING, Phase.SETTLING -> finishWithoutSurface()
            Phase.CLEARING -> enter(Phase.DONE, Action.FINISH)
            else -> Action.NONE
        }
    }
}
