package com.davidhayesbc.slopespeak

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

fun bluetoothOutputs(manager: AudioManager): List<AudioDeviceInfo> =
    manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

fun audioContextAllowed(manager: AudioManager, notifications: NotificationManager): Boolean =
    manager.mode == AudioManager.MODE_NORMAL &&
        manager.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
        notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

/** Explicit, one-shot, foreground synthetic probe. Never speaks real notification payloads. */
class ProbeAudioService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private lateinit var notifications: NotificationManager
    private var tts: TextToSpeech? = null
    private var wavFile: File? = null
    private var player: AudioTrack? = null
    private var focus: AudioFocusRequest? = null
    private var selected = -1
    private var speechGain = SpeechGain.DEFAULT_PERCENT
    private var active = false
    private var audible = false
    private var started = 0L
    private var speechStartFrame = 0
    private var finishFrame = 0
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private val routeListener = AudioRouting.OnRoutingChangedListener {
        if (active && audible && !routeOK()) finish("Stopped: audio route changed")
    }
    private val deviceListener = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            if (active && bluetoothOutputs(audio).none { it.id == selected })
                finish("Stopped: selected Bluetooth output disconnected")
        }
    }

    override fun onCreate() {
        super.onCreate()
        audio = requireNotNull(getSystemService(AudioManager::class.java))
        notifications = requireNotNull(getSystemService(NotificationManager::class.java))
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Speech test",
            NotificationManager.IMPORTANCE_LOW))
        audio.registerAudioDeviceCallback(deviceListener, handler)
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            finish("Test cancelled")
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        selected = intent?.getIntExtra("device", -1) ?: -1
        speechGain = SpeechGain.percent(intent?.getIntExtra("speechGain", SpeechGain.DEFAULT_PERCENT)
            ?: SpeechGain.DEFAULT_PERCENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, ProbeAudioService::class.java)
            .setAction(STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        startForeground(7101, Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_slopespeak).setContentTitle("SlopeSpeak test")
            .setContentText("Synthetic headset check only").setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop test", stop).build()).build())
        active = true
        ProbeState.busy = true
        if (ReaderState.armed) { finish("Stop reader before testing"); return START_NOT_STICKY }
        ProbeState.route = "Checking selected output"
        if (bluetoothOutputs(audio).none { it.id == selected }) {
            finish("No selected Bluetooth output connected")
            return START_NOT_STICKY
        }
        val delay = if (intent?.getBooleanExtra("delayed", false) == true) 10_000L else 0L
        ProbeState.result = if (delay > 0) "Test in 10 seconds" else "Preparing synthetic speech"
        handler.postDelayed({ if (active) initializeVoice() }, delay)
        handler.postDelayed({ if (active) finish("Test timed out") }, 45_000L)
        return START_NOT_STICKY
    }

    private fun initializeVoice() {
        if (!audioContextAllowed(audio, notifications)) {
            finish("Blocked: call, silent mode or Do Not Disturb"); return
        }
        try {
            tts = TextToSpeech(this) { status ->
                handler.post {
                    if (!active) return@post
                    val engine = tts ?: return@post finish("No speech engine")
                    if (status != TextToSpeech.SUCCESS) return@post finish("Speech engine unavailable")
                    val voice = engine.voices?.filter {
                        !it.isNetworkConnectionRequired && it.locale.language == Locale.ENGLISH.language &&
                            !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                    }?.sortedWith(compareByDescending<android.speech.tts.Voice> {
                        it.locale.country == Locale.getDefault().country
                    }.thenByDescending { it.quality })?.firstOrNull()
                    if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS)
                        return@post finish("No installed offline English voice")
                    ProbeState.voice = "Offline English voice available"
                    val file = File.createTempFile("synthetic-probe-", ".wav", cacheDir)
                    wavFile = file
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            handler.post { if (active) playWave(file) }
                        }
                        @Deprecated("Legacy callback")
                        override fun onError(utteranceId: String?) {
                            handler.post { if (active) finish("Offline synthesis failed") }
                        }
                    })
                    if (engine.synthesizeToFile("SlopeSpeak test. Your headset is being checked.",
                            Bundle(), file, "synthetic") != TextToSpeech.SUCCESS)
                        finish("Offline synthesis rejected")
                }
            }
        } catch (_: Exception) { finish("Offline speech unavailable") }
    }

    private fun routeOK(): Boolean {
        val track = player ?: return false
        val routes = if (Build.VERSION.SDK_INT >= 36) track.routedDevices.map { it.id }
            else listOfNotNull(track.routedDevice?.id)
        return RouteGate.permits(selected, bluetoothOutputs(audio).map { it.id }.toSet(), routes)
    }

    private fun playWave(file: File) {
        try {
            val wave = if (file.length() in 44L..2_000_000L) Wave.parse(file.readBytes()) else null
            file.delete()
            wavFile = null
            if (wave == null) return finish("Unsupported offline speech format")
            val output = bluetoothOutputs(audio).firstOrNull { it.id == selected }
                ?: return finish("Selected output disconnected")
            if (!audioContextAllowed(audio, notifications)) return finish("Audio context unavailable")
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener({ change ->
                    if (change != AudioManager.AUDIOFOCUS_GAIN && active) finish("Stopped: audio focus lost")
                }, handler).build()
            focus = request
            if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                return finish("Audio focus denied")
            // Silent prefix: let the actual playback route settle while the player is muted.
            speechStartFrame = wave.rate * 2
            finishFrame = speechStartFrame + wave.frames
            val pcm = ByteArray(finishFrame * wave.frameBytes)
            wave.pcm.copyInto(pcm, speechStartFrame * wave.frameBytes)
            val track = AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(wave.rate).setChannelMask(if (wave.channels == 1)
                        AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size).build()
            player = track
            if (track.state == AudioTrack.STATE_UNINITIALIZED || !track.setPreferredDevice(output))
                return finish("Could not select Bluetooth output")
            track.setVolume(0f)
            track.addOnRoutingChangedListener(routeListener, handler)
            if (track.write(pcm, 0, pcm.size) != pcm.size) return finish("Audio buffer rejected")
            started = SystemClock.elapsedRealtime()
            track.play()
            ProbeState.result = "Checking actual route with silent audio"
            handler.post(tick)
        } catch (_: Exception) { finish("Audio playback unavailable") }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            val track = player ?: return finish("No audio player")
            if (!notifications.areNotificationsEnabled() || !audioContextAllowed(audio, notifications)) return finish("Stopped: audio context changed")
            val frame = track.playbackHeadPosition
            val valid = routeOK()
            if (audible && !valid) return finish("Stopped: audio route changed")
            if (!audible && valid && frame > 0 && frame < speechStartFrame) {
                // Only a harmless synthetic phrase, never a real message.
                track.setVolume(SpeechGain.linear(speechGain))
                audible = true
                ProbeState.route = if (Build.VERSION.SDK_INT >= 36) "Selected output verified"
                    else "Selected output reported (single-route API)"
                ProbeState.result = "Playing synthetic phrase"
            }
            if (!audible && (frame >= speechStartFrame || SystemClock.elapsedRealtime() - started > 2500))
                return finish("Route unconfirmed; no speech")
            if (audible && frame >= finishFrame) return finish("Synthetic test completed")
            if (SystemClock.elapsedRealtime() - started > 15_000) return finish("Playback timed out")
            handler.postDelayed(this, 40)
        }
    }

    private fun finish(reason: String) {
        if (active) {
            ProbeState.result = reason
            if (!audible || !reason.contains("completed")) ProbeState.route = "No active test route"
        }
        cleanup()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    private fun cleanup() {
        active = false
        handler.removeCallbacksAndMessages(null)
        player?.let {
            runCatching { it.setVolume(0f); it.pause(); it.removeOnRoutingChangedListener(routeListener) }
            runCatching { it.release() }
        }
        player = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        tts?.let { it.stop(); it.shutdown() }
        tts = null
        wavFile?.delete()
        wavFile = null
        ProbeState.busy = false
    }
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (active) finish("Test cancelled")
        super.onTaskRemoved(rootIntent)
    }
    override fun onDestroy() {
        cleanup()
        audio.unregisterAudioDeviceCallback(deviceListener)
        super.onDestroy()
    }
    companion object {
        const val CHANNEL = "speech-probe"
        const val STOP = "com.davidhayesbc.slopespeak.STOP_PROBE"
        fun start(context: Context, device: Int, delayed: Boolean, gain: Int) {
            context.startForegroundService(Intent(context, ProbeAudioService::class.java)
                .putExtra("device", device).putExtra("delayed", delayed).putExtra("speechGain", SpeechGain.percent(gain)))
        }
    }
}
