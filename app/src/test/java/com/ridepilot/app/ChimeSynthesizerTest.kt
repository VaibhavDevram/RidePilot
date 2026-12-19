package com.ridepilot.app

import com.ridepilot.app.service.RideAlertAudioPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ChimeSynthesizerTest {

    @Test
    fun startAutomationChimeIsBetweenOneAndOnePointFiveSecondsWithCleanTail() {
        val sampleRate = 44_100
        val pcm = RideAlertAudioPlayer.synthesizeStartChimePcm(sampleRate)
        val durationSec = pcm.size.toDouble() / sampleRate
        assertEquals(1.25, durationSec, 0.01)

        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected audible chime peak", peak > 3000)

        val tailPeak = pcm.takeLast(50).maxOf { abs(it.toInt()) }
        assertTrue("Expected click-free tail fadeout, got $tailPeak", tailPeak < 200)
    }
}
