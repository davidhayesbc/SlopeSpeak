package com.davidhayesbc.slopespeak

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.app.NotificationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

/** Foreground, explicitly tapped, fixed synthetic phrase only. Never handles reader messages.
 * Unlike the headset/lock-screen probe, this auditions the voice on the normal media output.
 */
internal class VoiceAudition(
    context: Context,
    private val engine: TextToSpeech,
    private val report: (Boolean, String) -> Unit
) {
    private val audio = requireNotNull(context.getSystemService(AudioManager::class.java))
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var focus: AudioFocusRequest? = null
    private var sequence = 0L
    private var utterance: String? = null
    private val timeout = Runnable { finish("Sample timed out") }

    fun play(preferred: String?) {
        if (utterance != null || ReaderState.armed || ProbeState.busy) return
        if (audio.mode != AudioManager.MODE_NORMAL ||
            notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
            report(false, "Sample unavailable during a call or Do Not Disturb.")
            return
        }
        try {
            val actual = VoiceSettings.activate(engine, preferred)
            if (actual == null) { report(false, "No installed offline English voice."); return }
            val id = "voice-audition-${++sequence}"
            utterance = id
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener({ change ->
                    if (change != AudioManager.AUDIOFOCUS_GAIN && utterance == id) finish("Sample stopped: audio focus lost")
                }, handler).build()
            focus = request
            if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                finish("Sample unavailable: audio focus denied")
                return
            }
            if (engine.setAudioAttributes(attributes) != TextToSpeech.SUCCESS) {
                finish("Sample audio unavailable")
                return
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    handler.post { if (utterance == id && utteranceId == id) finish("Sample completed. $actual") }
                }
                @Deprecated("Legacy callback")
                override fun onError(utteranceId: String?) {
                    handler.post { if (utterance == id && utteranceId == id) finish("Offline voice sample failed") }
                }
            })
            report(true, "Playing sample")
            if (engine.speak("SlopeSpeak. This is how your announcements will sound.",
                    TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) {
                finish("Offline voice sample failed")
                return
            }
            handler.postDelayed(timeout, 15_000L)
        } catch (_: Exception) { finish("Voice sample unavailable") }
    }

    fun stop() { if (utterance != null) finish("Sample stopped") }

    private fun finish(message: String) {
        utterance = null
        handler.removeCallbacks(timeout)
        runCatching { engine.stop() }
        focus?.let { runCatching { audio.abandonAudioFocusRequest(it) } }
        focus = null
        report(false, message)
    }
}
