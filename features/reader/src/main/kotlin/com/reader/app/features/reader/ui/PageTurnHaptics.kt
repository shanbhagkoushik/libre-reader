package com.reader.app.features.reader.ui

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants as Haptic
import android.view.View
import kotlin.math.abs

internal enum class Tick { SOFT, LIGHT, FIRM }

internal fun foldStrength(velocity: Float): Tick =
    if (abs(velocity) < 1.5f) Tick.SOFT else Tick.LIGHT

internal class TickGate {
    private var lastTick: Long? = null

    fun tick(event: TurnEvent, velocity: Float, now: Long): Tick? {
        val elapsed = lastTick?.let { now - it } ?: Long.MAX_VALUE
        val tick = when (event) {
            TurnEvent.START -> if (elapsed >= 65) Tick.LIGHT else null
            TurnEvent.FOLD -> if (elapsed >= 100) foldStrength(velocity) else null
            TurnEvent.COMPLETE -> Tick.FIRM
            else -> null
        }
        if (tick != null) lastTick = now
        return tick
    }
}

internal class PageTurnHaptics(private val view: View) : PageTurnFeedback {
    private val gate = TickGate()

    override fun onTurn(event: TurnEvent, progress: Float, velocity: Float, direction: Int) {
        if (event == TurnEvent.MOVE || !view.hasWindowFocus() || !view.isHapticFeedbackEnabled) return
        val code = when (gate.tick(event, velocity, SystemClock.uptimeMillis())) {
            null -> return
            Tick.SOFT -> if (Build.VERSION.SDK_INT >= 34) Haptic.SEGMENT_FREQUENT_TICK else Haptic.CLOCK_TICK
            Tick.LIGHT -> if (Build.VERSION.SDK_INT >= 34) Haptic.SEGMENT_TICK else Haptic.CLOCK_TICK
            Tick.FIRM -> if (Build.VERSION.SDK_INT >= 30) Haptic.CONFIRM else Haptic.KEYBOARD_TAP
        }
        // No override flags. The platform enforces the user's touch-feedback preference.
        view.performHapticFeedback(code)
    }
}
