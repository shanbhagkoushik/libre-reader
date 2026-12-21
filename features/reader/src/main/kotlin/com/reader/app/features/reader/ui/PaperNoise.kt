package com.reader.app.features.reader.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

internal const val PAPER_RATE = 24000
private fun speed(velocity: Float) = (abs(velocity) / 4f).coerceAtMost(1f)
internal fun rustleGain(velocity: Float) = 0.065f * sqrt(speed(velocity))
internal fun rustlePitchHz(velocity: Float) = 850f + 2350f * speed(velocity)

/** A high-pass and low-pass in series move the noise band with the fold. */
internal class PaperNoise(private val random: Random = Random.Default) {
    private var low = 0f
    private var high = 0f
    private var gain = 0f
    private var flutter = 1f

    private fun coefficient(hz: Float) = 1f - exp((-2 * PI * hz / PAPER_RATE).toFloat())

    fun fill(pcm: ShortArray, velocity: Float): Boolean {
        val target = rustleGain(velocity)
        val center = rustlePitchHz(velocity)
        val lower = coefficient(center * .55f)
        val upper = coefficient(center * 1.8f)
        val response = if (target > gain) .005f else .0015f
        val texture = .65f + .35f * random.nextFloat()
        for (i in pcm.indices) {
            val noise = 2f * random.nextFloat() - 1f
            low += lower * (noise - low)
            high += upper * (noise - low - high)
            gain += response * (target - gain)
            flutter += .01f * (texture - flutter)
            pcm[i] = (high * flutter * gain * Short.MAX_VALUE).toInt().toShort()
        }
        return gain > .0001f
    }
}
