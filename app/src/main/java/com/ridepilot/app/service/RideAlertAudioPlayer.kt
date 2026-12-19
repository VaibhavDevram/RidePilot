package com.ridepilot.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.LocaleHelper
import com.ridepilot.app.domain.model.AppLanguage
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Plays a gentle 3-4 second notification ring and speaks a short confirmation
 * in the driver's selected language (English, Hindi, or Marathi) whenever RidePilot
 * accepts a ride or delivery order.
 */
object RideAlertAudioPlayer {

    private const val RING_DURATION_MS = 2_200L
    private const val TTS_CLEANUP_DELAY_MS = 5_500L
    private const val CHIME_SAMPLE_RATE = 44_100
    private const val CHIME_DURATION_SEC = 1.25

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var activeRingtone: Ringtone? = null
    private var activeTts: TextToSpeech? = null
    @Volatile
    private var activeChimeTrack: AudioTrack? = null

    /**
     * Plays a pleasant ~1.25-second ascending harmonic sparkle chime when the driver
     * starts automation. (No sound is played when stopping automation.)
     */
    fun playStartAutomationChime() {
        thread(isDaemon = true, name = "ridepilot-start-chime") {
            runCatching {
                stopActiveChime()
                val samples = synthesizeStartChimePcm()
                val byteSize = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(CHIME_SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                activeChimeTrack = track
                track.play()

                mainHandler.postDelayed({
                    runCatching {
                        if (activeChimeTrack === track) {
                            track.stop()
                            track.release()
                            activeChimeTrack = null
                        } else {
                            track.release()
                        }
                    }
                }, 1_450L)
            }
        }
    }

    internal fun synthesizeStartChimePcm(sampleRate: Int = CHIME_SAMPLE_RATE): ShortArray {
        val totalSamples = (sampleRate * CHIME_DURATION_SEC).roundToInt()
        val output = ShortArray(totalSamples)
        // Warm ascending major arpeggio: C5 -> E5 -> G5 -> C6
        val notes = listOf(
            0.00 to 523.25,
            0.13 to 659.25,
            0.26 to 783.99,
            0.40 to 1046.50
        )

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for ((startSec, freq) in notes) {
                val localT = t - startSec
                if (localT >= 0.0) {
                    val attack = (localT / 0.012).coerceAtMost(1.0)
                    val decayRate = if (freq > 900.0) 4.2 else 5.5
                    val env = attack * exp(-decayRate * localT)
                    val fundamental = sin(2.0 * PI * freq * localT)
                    val overtone = 0.18 * sin(2.0 * PI * (freq * 2.0) * localT) * exp(-8.0 * localT)
                    mix += (fundamental + overtone) * env
                }
            }
            // Global tail fade over last 120ms to guarantee click-free stop
            val remaining = CHIME_DURATION_SEC - t
            val tailFade = if (remaining < 0.12) (remaining / 0.12).coerceIn(0.0, 1.0) else 1.0
            val scaled = (mix * 0.28 * tailFade * Short.MAX_VALUE).roundToInt()
            output[i] = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return output
    }

    private fun stopActiveChime() {
        runCatching {
            activeChimeTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
            activeChimeTrack = null
        }
    }

    fun playAcceptedAlert(
        context: Context,
        language: AppLanguage,
        fareRupees: Double?
    ) {
        val appContext = context.applicationContext
        val localizedRes = LocaleHelper.localizedResources(appContext, language)
        val spokenText = if (fareRupees != null && fareRupees > 0.0) {
            localizedRes.getString(R.string.voice_ride_accepted_fare, fareRupees.roundToInt())
        } else {
            localizedRes.getString(R.string.voice_ride_accepted_generic)
        }

        mainHandler.post {
            stopCurrent()
            playShortRing(appContext)
            mainHandler.postDelayed({
                speakMessage(appContext, language, spokenText)
            }, 900L)
        }
    }

    private fun playShortRing(context: Context) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: return
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            activeRingtone = ringtone
            ringtone.play()
            mainHandler.postDelayed({
                runCatching {
                    if (activeRingtone === ringtone && ringtone.isPlaying) {
                        ringtone.stop()
                    }
                }
            }, RING_DURATION_MS)
        }
    }

    private fun speakMessage(context: Context, language: AppLanguage, text: String) {
        var ttsInstance: TextToSpeech? = null
        ttsInstance = TextToSpeech(context) { status ->
            val engine = ttsInstance ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val targetLocale = when (language) {
                    AppLanguage.ENGLISH -> Locale.forLanguageTag("en-IN")
                    AppLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
                    AppLanguage.MARATHI -> Locale.forLanguageTag("mr-IN")
                }
                val availability = engine.setLanguage(targetLocale)
                if (availability == TextToSpeech.LANG_MISSING_DATA ||
                    availability == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    // Fallback to Indian Hindi/English if regional voice pack isn't downloaded
                    val fallback = if (language == AppLanguage.MARATHI) {
                        Locale.forLanguageTag("hi-IN")
                    } else {
                        Locale.forLanguageTag("en-IN")
                    }
                    engine.setLanguage(fallback)
                }
                engine.setSpeechRate(0.95f)
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ridepilot_accept_alert")
            }
            mainHandler.postDelayed({
                runCatching {
                    if (activeTts === engine) {
                        engine.stop()
                        engine.shutdown()
                        activeTts = null
                    }
                }
            }, TTS_CLEANUP_DELAY_MS)
        }
        activeTts = ttsInstance
    }

    private fun stopCurrent() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            activeRingtone?.let { if (it.isPlaying) it.stop() }
            activeRingtone = null
        }
        runCatching {
            activeTts?.stop()
            activeTts?.shutdown()
            activeTts = null
        }
    }
}
