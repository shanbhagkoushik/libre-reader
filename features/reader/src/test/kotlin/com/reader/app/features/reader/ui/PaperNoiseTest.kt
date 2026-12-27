package com.reader.app.features.reader.ui

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PaperNoiseTest {
    @Test fun defaultIsSilentAndBothDirectionsUseTheSameLimits() {
        assertFalse(PaperSettings().sounds)
        assertEquals(0f, rustleGain(0f), 0f)
        for (value in listOf(.5f, 1f, 3f)) {
            assertTrue(rustleGain(value) < rustleGain(value + .5f))
            assertTrue(rustlePitchHz(value) < rustlePitchHz(value + .5f))
            assertEquals(rustleGain(value), rustleGain(-value), 0f)
            assertEquals(rustlePitchHz(value), rustlePitchHz(-value), 0f)
        }
        assertEquals(.065f, rustleGain(100f), .0001f)
        assertEquals(3200f, rustlePitchHz(100f), .01f)
    }

    @Test fun noiseFadesInsteadOfCuttingOffWhenMotionStops() {
        val noise = PaperNoise(Random(12))
        val pcm = ShortArray(PAPER_RATE / 100)
        assertFalse(noise.fill(pcm, 0f))
        assertTrue(pcm.all { it.toInt() == 0 })
        repeat(10) { assertTrue(noise.fill(pcm, 5f)) }
        assertTrue(noise.fill(pcm, 0f))
        assertTrue(pcm.any { abs(it.toInt()) > 20 })
        repeat(24) { noise.fill(pcm, 0f) }
        assertFalse(noise.fill(pcm, 0f))
        assertTrue(pcm.all { abs(it.toInt()) <= 1 })
    }
}
