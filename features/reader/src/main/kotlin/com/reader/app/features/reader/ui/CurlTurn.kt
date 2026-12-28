package com.reader.app.features.reader.ui

/** One UI-thread turn. Late callbacks from a previous turn cannot advance this one. */
internal class CurlTurn(val delta: Int, val interactive: Boolean) {
    enum class Phase { CAPTURING, FIRST_FRAME, DESTINATION, DRAGGING, SETTLING, RESTORING, CLEARING, DIRECT, DONE }
    enum class Action { NONE, SHOW, ADVANCE, DRAG, COMPLETE, CANCEL, RESTORE, CLEAR, FINISH, DIRECT }

    var phase = Phase.CAPTURING
        private set
    private var decision: Boolean? = if (interactive) null else true
    private var surfaceLost = false
    private val queued = ArrayDeque<Int>()
    val canOverlap get() = phase == Phase.SETTLING && decision == true && !surfaceLost
    val hasNext get() = queued.isNotEmpty()

    fun transferPending(next: CurlTurn) {
        while (queued.isNotEmpty()) next.queued.addLast(queued.removeFirst())
    }
    var playFullAnimation = !interactive
        private set

    fun queueNext(delta: Int, progress: Float, explicitGesture: Boolean = false) {
        if (decision != true || surfaceLost || phase == Phase.DONE) return
        if (explicitGesture || (phase == Phase.SETTLING && progress >= .65f)) {
            if (queued.size < 4) queued.addLast(delta)
        }
    }

    fun takeNext(): Int? {
        if (phase != Phase.DONE && !canOverlap) return null
        return queued.removeFirstOrNull()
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

    fun renderFailed(): Action {
        queued.clear()
        return failureAction()
    }

    private fun failureAction(): Action = when {
        phase != Phase.DESTINATION && phase != Phase.RESTORING -> Action.NONE
        surfaceLost -> enter(Phase.DONE, Action.FINISH)
        else -> enter(Phase.CLEARING, Action.CLEAR)
    }

    fun unavailable(): Action {
        surfaceLost = true
        // The destination was shown speculatively. Losing the surface ends
        // an unfinished gesture, even if its destination is still loading.
        if (phase == Phase.DESTINATION && decision == null) decision = false
        queued.clear()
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

internal fun curlResponse(seconds: Float): Float =
    1f - kotlin.math.exp(-seconds.coerceIn(0f, 0.1f) / 0.0146f)

internal fun settleMillis(distance: Float, towardTarget: Float, tap: Boolean): Long {
    if (tap) return 310L
    val base = 115f + 215f * kotlin.math.sqrt(distance.coerceIn(0f, 1f))
    return (base / (1f + 0.16f * towardTarget.coerceIn(-0.5f, 6f))).toLong().coerceIn(100, 355)
}

internal fun snapshotScale(w: Int, h: Int, lowMemory: Boolean): Float {
    val edge = if (lowMemory) 1600f else 2880f
    val pixels = if (lowMemory) 1_400_000f else 3_600_000f
    return minOf(1f, edge / maxOf(w, h), kotlin.math.sqrt(pixels / w / h))
}

internal fun curlRadius(speed: Float): Float =
    0.077f + 0.061f / (1f + kotlin.math.abs(speed) * 0.48f)

// Coordinates are measured in page widths. The normal points from the
// fingertip to the grabbed material point. Each transverse strip has its own
// bend radius and axis, with the central strip constrained by the finger.
internal class SheetFold {
    var nx = 1f
    var ny = 0f
    var axis = 1f
    var radius = .115f
    var curvature = 0f
    var anchorX = 1f
    var anchorY = .5f

    fun solve(x: Float, y: Float, fingerX: Float, fingerY: Float, aspect: Float,
              bend: Float, progress: Float, grip: Float, flex: Float) {
        anchorX = x
        anchorY = y / aspect
        val dx = (x - fingerX).coerceAtLeast(0f)
        val dy = (y - fingerY) / aspect
        val distance = kotlin.math.hypot(dx, dy)
        val angle = kotlin.math.atan2(dy, dx) * grip
        nx = kotlin.math.cos(angle)
        ny = kotlin.math.sin(angle)
        val pi = kotlin.math.PI.toFloat()
        // The semicircle consumes pi*r of paper. Its remaining flat flap
        // reflects across the axis, giving the exact inverse pin constraint.
        val heldRadius = minOf(bend, distance / pi)
        radius = (bend + (heldRadius - bend) * grip).coerceAtLeast(.00001f)
        val heldAxis = anchorX * nx + anchorY * ny - (distance + pi * radius) * .5f
        val freeAxis = computePageCurlCylinderAxis(progress, radius)
        axis = freeAxis + (heldAxis - freeAxis) * grip
        val corner = kotlin.math.abs(y - .5f) * 2f
        curvature = (0.12f + .72f * corner * corner) * flex * (1f - progress)
    }
}

// Exact critically damped mass-spring solution. Velocity is in page widths/s.
internal class PaperSpring {
    var position = 0f
    var velocity = 0f
    fun advance(target: Float, frequency: Float, dt: Float) {
        val displacement = position - target
        val impulse = velocity + frequency * displacement
        val decay = kotlin.math.exp(-frequency * dt)
        position = target + (displacement + impulse * dt) * decay
        velocity = (velocity - frequency * impulse * dt) * decay
    }
}

internal fun followUpTurn(x: Float, dx: Float, dy: Float, width: Float, slop: Float, ms: Long): Int {
    val travel = kotlin.math.abs(dx)
    if (travel < slop && kotlin.math.abs(dy) < slop && ms < 450) {
        return when {
            x < width * .30f -> -1
            x > width * .70f -> 1
            else -> 0
        }
    }
    if (travel <= slop || travel < kotlin.math.abs(dy) * 1.2f) return 0
    if (travel < width * .12f && (travel < width * .04f || travel * 1000 / ms.coerceAtLeast(1) < 380f)) return 0
    return if (dx < 0) 1 else -1
}
