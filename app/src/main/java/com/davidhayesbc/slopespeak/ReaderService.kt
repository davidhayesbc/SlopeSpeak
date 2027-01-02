package com.davidhayesbc.slopespeak

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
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
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import android.service.quicksettings.TileService

/** Explicit foreground session, no background service starts, no persisted audio or text. */
class ReaderService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private lateinit var nm: NotificationManager
    private var selected = -1
    private var selectedFingerprint: String? = null
    private var gain = SpeechGain.DEFAULT_PERCENT
    private var active = false
    private var generation = 0
    private var startup = false
    private val fresh = FreshEvents()
    private val freshMountain = FreshMountainAlerts()
    private val liftPoller = LiftFeedPoller(h, WbLiftFeedProvider(),
        canPoll = { directFeedAllowed() },
        updateStatus = { ReaderState.liftFeedStatus = it },
        onTransitions = { changes, observedAt ->
            changes.filter { it.lift in RuleStore.mountain.lifts }.forEach { alert ->
                ReaderState.liftFeedTransitions++
                ReaderState.receiveMountain?.invoke(alert, observedAt, "wb-direct:${alert.lift.name}")
            }
        }, onSnapshot = {
            ReaderState.liftFeedPolls++
            ReaderState.liftFeedLastSuccess = SystemClock.elapsedRealtime()
        })
    private fun directFeedAllowed() = active && ReaderState.realEnabled && allowed() && connected() &&
        RuleStore.mountain.enabled(MountainSource.Direct, ReaderState.mode) && RuleStore.mountain.lifts.isNotEmpty()
    private fun refreshDirectFeed() {
        if (directFeedAllowed()) liftPoller.start(RuleStore.mountain.pollInterval)
        else liftPoller.stop()
    }
    private data class Item(val phrase: String, val at: Long, val welcome: Boolean, val key: String? = null,
        val lift: AlpineLift? = null)
    private var currentKey: String? = null
    private var currentLift: AlpineLift? = null
    private val pending = ArrayDeque<Item>()
    private var engine: TextToSpeech? = null
    private var memory: ParcelFileDescriptor? = null
    private var focus: AudioFocusRequest? = null
    private var track: AudioTrack? = null
    private var samples: ByteArray? = null
    private var silence = ByteArray(0)
    private var offset = 0
    private var framesWritten = 0
    private var frameBytes = 2
    private var chunk = 0
    private var started = 0L
    private var routed = false
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val routeChange = AudioRouting.OnRoutingChangedListener {
        if (active && routed && !routeOK()) end("Stopped: output route changed")
    }
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            if (active && !connected()) end("Stopped: selected headset disconnected")
        }
    }

    override fun onCreate() {
        super.onCreate()
        audio = requireNotNull(getSystemService(AudioManager::class.java))
        nm = requireNotNull(getSystemService(NotificationManager::class.java))
        audio.registerAudioDeviceCallback(devices, h)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reader session", NotificationManager.IMPORTANCE_LOW))
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            end("Reader stopped")
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        val stop = PendingIntent.getService(this, 5, Intent(this, ReaderService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(this, 6, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        startForeground(7110, Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_slopespeak)
            .setContentTitle("SlopeSpeak ride").setContentText("Announcements through your selected headset")
            .setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null, "Stop ride", stop).build()).build())
        selected = intent?.getIntExtra("device", -1) ?: -1
        gain = SpeechGain.percent(intent?.getIntExtra("gain", SpeechGain.DEFAULT_PERCENT) ?: SpeechGain.DEFAULT_PERCENT)
        ProbeState.appliedGain = "Not prepared"
        ReaderState.mode = if (intent?.getStringExtra("mode") == Mode.Work.name) Mode.Work else Mode.Leisure
        if (Build.VERSION.SDK_INT < 36 || !allowed() || ProbeState.busy || !connected()) {
            end("Cannot start: Android 16+, listener, selected headset and normal audio required")
            return START_NOT_STICKY
        }
        RuleStore.load(this)
        if (!RuleStore.valid) { end("Could not load reader rules"); return START_NOT_STICKY }
        active = true
        selectedFingerprint = bluetoothOutputs(audio).firstOrNull { it.id == selected }?.let { HeadsetSetup.fingerprint(it) }
        ReaderState.deviceId = selected
        ReaderState.armed = true
        runCatching { TileService.requestListeningState(this, ComponentName(this, ReaderTile::class.java)) }
        ReaderState.realEnabled = false
        ReaderState.enabledAt = Long.MAX_VALUE
        ReaderState.announced = 0
        ReaderState.skipped = 0
        ReaderState.unidentified = 0
        ReaderState.received = 0
        ReaderState.mountainReceived = 0
        ReaderState.mountainQueued = 0
        ReaderState.liftFeedTransitions = 0
        ReaderState.liftFeedPolls = 0
        ReaderState.liftFeedLastSuccess = 0L
        ReaderState.resetReasons()
        ReaderState.lastDecision = "Waiting for a new message"
        ReaderState.status = "Connecting to headset"
        ReaderState.receiveMessage = { key, time, phrase, notificationKey ->
            if (active && ReaderState.realEnabled && allowed() && connected() &&
                fresh.accept(key, time, ReaderState.enabledAt, System.currentTimeMillis())) {
                if (pending.size < 4) {
                    pending.addLast(Item(phrase, SystemClock.elapsedRealtime(), false, notificationKey))
                    ReaderState.queueDepth = pending.size
                    drain()
                } else ReaderState.suppressed("Queue full; new message ignored")
            } else if (active) ReaderState.suppressed("Duplicate, stale or unavailable event ignored")
        }
        ReaderState.receiveMountain = { alert, time, notificationKey ->
            if (active && ReaderState.realEnabled && allowed() && connected()) {
                val now = System.currentTimeMillis()
                val result = freshMountain.receive(RuleStore.mountain, alert, ReaderState.mode, time,
                    ReaderState.enabledAt, now, supersede = { lift ->
                        // Any fresh changed state supersedes older speech, even if this state is muted.
                        pending.removeAll { it.lift == lift }
                        ReaderState.queueDepth = pending.size
                        if (currentLift == lift) {
                            clearUtterance()
                            ReaderState.status = "Announcements on - ${ReaderState.mode.name}"
                        }
                    }, announce = {
                        val lift = (alert as? MountainAlert.Lift)?.lift
                        if (pending.size < 4) {
                            pending.addLast(Item(alert.phrase, SystemClock.elapsedRealtime() - (now - time).coerceAtLeast(0L),
                                false, notificationKey, lift))
                            ReaderState.mountainQueued++
                            ReaderState.queueDepth = pending.size
                        } else ReaderState.suppressed("Queue full; mountain alert ignored")
                    })
                when (result) {
                    MountainDelivery.Filtered -> ReaderState.suppressed("Mountain lift or category filtered")
                    MountainDelivery.DuplicateOrStale -> ReaderState.suppressed("Duplicate, stale or unavailable mountain alert ignored")
                    MountainDelivery.SilentTransition -> ReaderState.suppressed("Mountain state updated; announcement filtered")
                    MountainDelivery.Announce -> Unit
                }
                // Also resume unrelated queued speech after a muted state cancels active speech.
                drain()
            } else if (active) ReaderState.suppressed("Duplicate, stale or unavailable mountain alert ignored")
        }
        ReaderState.cancelNotification = { key ->
            pending.removeAll { it.key == key }
            ReaderState.queueDepth = pending.size
            if (currentKey == key) {
                clearUtterance()
                ReaderState.suppressed("Notification removed; speech cancelled")
                drain()
            }
        }
        ReaderState.policyChanged = {
            if (active && ReaderState.realEnabled) {
                // A changed rule cannot leave speech or messages prepared under the old rule.
                pending.clear()
                ReaderState.queueDepth = 0
                if (ReaderState.busy) clearUtterance()
                ReaderState.enabledAt = System.currentTimeMillis()
                ReaderState.status = "Rules saved; waiting for new messages"
                refreshDirectFeed()
            }
        }
        ReaderState.changeMode = { mode ->
            if (active && mode != ReaderState.mode) {
                pending.clear()
                ReaderState.queueDepth = 0
                if (ReaderState.realEnabled && ReaderState.busy) clearUtterance()
                ReaderState.mode = mode
                if (ReaderState.realEnabled) {
                    ReaderState.enabledAt = System.currentTimeMillis()
                    ReaderState.status = "Announcements on - ${mode.name}"
                    refreshDirectFeed()
                }
            }
        }
        ReaderState.stop = { end(it) }
        // The explicit Start ride action authorizes only this selected output.
        // Start with a harmless welcome; actual route is verified while muted.
        // No extra test session or user confirmation is required.
        pending.addLast(Item("SlopeSpeak ready", SystemClock.elapsedRealtime(), true))
        ReaderState.queueDepth = pending.size
        drain()
        h.post(watch)
        h.postDelayed({ end("Ride ended after eight hours; start again explicitly") }, 8 * 60 * 60 * 1000L)
        return START_NOT_STICKY
    }
    private fun enableReader() {
        ReaderState.enabledAt = System.currentTimeMillis()
        fresh.clear()
        freshMountain.clear()
        ReaderState.realEnabled = true
        refreshDirectFeed()
        ReaderState.status = "Announcements on - ${ReaderState.mode.name}"
    }
    private fun allowed(): Boolean = ProbeState.listenerConnected && nm.areNotificationsEnabled() &&
        nm.isNotificationListenerAccessGranted(ComponentName(this, ProbeListener::class.java)) &&
        nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE &&
        audioContextAllowed(audio, nm)
    private fun connected() = bluetoothOutputs(audio).any {
        it.id == selected && (selectedFingerprint == null || HeadsetSetup.fingerprint(it) == selectedFingerprint)
    }
    private val watch = object : Runnable {
        override fun run() {
            if (!active) return
            if (!allowed() || !connected()) return end("Stopped: permission, route or audio context changed")
            h.postDelayed(this, 500)
        }
    }
    private fun drain() {
        if (!active || ReaderState.busy) return
        while (pending.isNotEmpty()) {
            val item = pending.removeFirst()
            ReaderState.queueDepth = pending.size
            if (SystemClock.elapsedRealtime() - item.at > 30_000 || (!item.welcome && !ReaderState.realEnabled)) {
                ReaderState.suppressed("Expired event ignored")
                continue
            }
            if (!allowed() || !connected()) return end("Stopped: output or permission unavailable")
            if (Build.VERSION.SDK_INT >= 36) begin(item)
            return
        }
    }
    @RequiresApi(36)
    private fun begin(item: Item) {
        startup = item.welcome
        currentKey = item.key
        currentLift = item.lift
        ReaderState.busy = true
        ReaderState.status = "Preparing local speech"
        val token = ++generation
        h.postDelayed({
            if (active && generation == token && ReaderState.busy) {
                if (track != null) end("Playback timed out")
                else speechFailed("Speech synthesis timed out")
            }
        }, 25_000)
        try {
            engine = TextToSpeech(this) { status ->
                h.post {
                    if (!active || generation != token) return@post
                    try {
                        val tts = engine ?: return@post speechFailed("No speech engine")
                        if (status != TextToSpeech.SUCCESS) return@post speechFailed("Speech engine unavailable")
                        ProbeState.voice = VoiceSettings.activate(tts, VoiceSettings.preferred(this))
                            ?: return@post speechFailed("No installed offline English voice")
                        // Anonymous RAM-backed, seekable descriptor: no real audio file on disk.
                        val fd = Os.memfd_create("slopespeak-audio", 0)
                        val output = try { ParcelFileDescriptor.dup(fd) } finally { Os.close(fd) }
                        memory = output
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                h.post { if (active && generation == token) prepareTrack() }
                            }
                            @Deprecated("Legacy callback")
                            override fun onError(utteranceId: String?) {
                                h.post { if (active && generation == token) speechFailed("Offline synthesis failed") }
                            }
                        })
                        val result = ParcelFileDescriptor.dup(output.fileDescriptor).use {
                            tts.synthesizeToFile(item.phrase, Bundle(), it, "reader-$token")
                        }
                        if (result != TextToSpeech.SUCCESS) speechFailed("Offline synthesis rejected")
                    } catch (_: Exception) { speechFailed("Offline synthesis unavailable") }
                }
            }
        } catch (_: Exception) { speechFailed("Offline speech unavailable") }
    }
    private fun routeOK(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val routes = track?.routedDevices?.map { it.id }.orEmpty()
        return RouteGate.permits(selected, bluetoothOutputs(audio).map { it.id }.toSet(), routes)
    }
    /** An individual synthesis/content failure must not disarm an established ride.
     * Route, permission, focus, and startup failures remain hard stops. */
    private fun speechFailed(reason: String) {
        if (!active) return
        if (!SpeechFailurePolicy.canContinue(startup, ReaderState.realEnabled, allowed(), connected(), track != null)) {
            end(reason)
            return
        }
        clearUtterance()
        ReaderState.suppressed(reason)
        ReaderState.status = "Announcements on - ${ReaderState.mode.name}"
        drain()
    }

    private fun prepareTrack() {
        val wave = try {
            val fd = memory ?: return speechFailed("No synthesized audio")
            val size = Os.fstat(fd.fileDescriptor).st_size
            if (size !in 44L..Wave.MAX_BYTES.toLong())
                return speechFailed(WaveFailure.SIZE.reason)
            Os.lseek(fd.fileDescriptor, 0L, OsConstants.SEEK_SET)
            val bytes = ByteArray(size.toInt())
            try {
                val input = ParcelFileDescriptor.AutoCloseInputStream(fd)
                memory = null // the stream now owns this descriptor
                input.use { stream ->
                    var count = 0
                    while (count < bytes.size) {
                        val read = stream.read(bytes, count, bytes.size - count)
                        if (read <= 0) break
                        count += read
                    }
                    if (count != bytes.size) return speechFailed("Incomplete speech")
                }
                when (val result = Wave.inspect(bytes)) {
                    is WaveResult.Valid -> result.wave
                    is WaveResult.Invalid -> return speechFailed(result.failure.reason)
                }
            } finally {
                bytes.fill(0)
            }
        } catch (_: Exception) {
            return speechFailed("Speech audio could not be decoded")
        }
        try {
            samples = wave.pcm
            ProbeState.appliedGain = SpeechGain.boostPcm16(wave.pcm, gain).label()
            val output = bluetoothOutputs(audio).firstOrNull { it.id == selected }
                ?: return end("Selected output disconnected")
            if (!allowed()) return end("Audio context unavailable")
            val focusGeneration = generation
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener({ change ->
                    if (active && generation == focusGeneration && change != AudioManager.AUDIOFOCUS_GAIN) end("Stopped: audio focus lost")
                }, h).build()
            focus = request
            if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return end("Audio focus denied")
            val channel = if (wave.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
            frameBytes = wave.frameBytes
            chunk = (wave.rate / 50) * frameBytes
            silence = ByteArray(chunk)
            val minBuffer = AudioTrack.getMinBufferSize(wave.rate, channel, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuffer <= 0) return end("Audio buffer unavailable")
            val player = AudioTrack.Builder().setAudioAttributes(attrs)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(wave.rate).setChannelMask(channel).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(minBuffer, chunk * 3)).build()
            track = player
            player.setVolume(0f)
            if (player.state != AudioTrack.STATE_INITIALIZED || !player.setPreferredDevice(output)) return end("Could not select headset")
            player.addOnRoutingChangedListener(routeChange, h)
            offset = 0
            framesWritten = 0
            routed = false
            started = SystemClock.elapsedRealtime()
            player.play()
            ReaderState.status = "Checking actual playback route"
            h.post(tick)
        } catch (_: Exception) { end("Audio playback unavailable") }
    }
    private val tick = object : Runnable {
        override fun run() {
            try { runTick() } catch (_: Exception) { end("Playback stopped unexpectedly") }
        }
        private fun runTick() {
            if (!active) return
            val player = track ?: return end("No active audio")
            val pcm = samples ?: return end("No speech samples")
            if (!allowed() || !connected()) return end("Stopped: context changed")
            val valid = routeOK()
            if (routed && !valid) return end("Stopped: output route changed")
            if (!routed && valid && player.playbackHeadPosition > 0) {
                if (player.setVolume(SpeechGain.linear(gain)) != AudioTrack.SUCCESS) return end("Speech gain unavailable")
                routed = true
                ProbeState.route = "Selected output verified"
            }
            if (!routed && SystemClock.elapsedRealtime() - started > 2_500) return end("Route unconfirmed; no speech")
            // Supply small non-blocking chunks only after actual route is verified.
            val sent = if (!routed) player.write(silence, 0, silence.size, AudioTrack.WRITE_NON_BLOCKING)
                else if (offset < pcm.size) {
                    if (!routeOK()) return end("Stopped: output route changed")
                    player.write(pcm, offset, minOf(chunk, pcm.size - offset), AudioTrack.WRITE_NON_BLOCKING)
                        .also { if (it > 0) offset += it }
                } else 0
            if (sent < 0) return end("Audio buffer rejected")
            framesWritten += sent / frameBytes
            if (routed && offset >= pcm.size && player.playbackHeadPosition >= framesWritten) {
                complete()
                return
            }
            if (SystemClock.elapsedRealtime() - started > 15_000) return end("Playback timed out")
            h.postDelayed(this, 10)
        }
    }
    private fun complete() {
        val welcome = startup
        clearUtterance()
        if (welcome) {
            if (!allowed() || !connected()) return end("Stopped: headset or context changed")
            bluetoothOutputs(audio).firstOrNull { it.id == selected }?.let { HeadsetSetup.remember(this, it) }
            enableReader()
        } else {
            ReaderState.announced++
            ReaderState.lastDecision = "Announcement played"
            ReaderState.status = "Announcements on - ${ReaderState.mode.name}"
        }
        drain()
    }
    private fun clearUtterance() {
        generation++
        currentKey = null
        currentLift = null
        h.removeCallbacks(tick)
        track?.let {
            runCatching { it.setVolume(0f); it.pause(); it.flush(); it.removeOnRoutingChangedListener(routeChange) }
            runCatching { it.release() }
        }
        track = null
        samples?.fill(0)
        samples = null
        focus?.let { runCatching { audio.abandonAudioFocusRequest(it) } }
        focus = null
        engine?.let { runCatching { it.stop(); it.shutdown() } }
        engine = null
        memory?.let { runCatching { it.close() } }
        memory = null
        routed = false
        ReaderState.busy = false
    }
    private fun clearSession() {
        active = false
        liftPoller.stop()
        h.removeCallbacksAndMessages(null)
        clearUtterance()
        pending.clear()
        fresh.clear()
        freshMountain.clear()
        ReaderState.queueDepth = 0
        ReaderState.armed = false
        ReaderState.deviceId = null
        runCatching { TileService.requestListeningState(this, ComponentName(this, ReaderTile::class.java)) }
        ReaderState.realEnabled = false
        ReaderState.enabledAt = Long.MAX_VALUE
        ReaderState.receiveMessage = null
        ReaderState.receiveMountain = null
        ReaderState.cancelNotification = null
        ReaderState.policyChanged = null
        ReaderState.changeMode = null
        ReaderState.stop = null
        ProbeState.route = "No active reader route"
    }
    private fun end(reason: String) {
        clearSession()
        ReaderState.status = reason
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (active) end("Reader stopped")
        super.onTaskRemoved(rootIntent)
    }
    override fun onDestroy() {
        if (active) ReaderState.status = "Reader stopped by Android"
        clearSession()
        liftPoller.close()
        audio.unregisterAudioDeviceCallback(devices)
        super.onDestroy()
    }
    companion object {
        const val CHANNEL = "reader-session"
        const val STOP = "com.davidhayesbc.slopespeak.STOP_READER"
        fun start(context: Context, device: Int, mode: Mode, gain: Int) {
            if (Build.VERSION.SDK_INT < 36) return
            context.startForegroundService(Intent(context, ReaderService::class.java)
                .putExtra("device", device).putExtra("mode", mode.name).putExtra("gain", gain))
        }
    }
}
