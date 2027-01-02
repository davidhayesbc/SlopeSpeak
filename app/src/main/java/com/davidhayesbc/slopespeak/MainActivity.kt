package com.davidhayesbc.slopespeak

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(primary = Color(0xFF7FDACD)) else
                lightColorScheme(primary = Color(0xFF126C67), surface = Color(0xFFF5FBFA))
            MaterialTheme(colorScheme = scheme) { SlopeSpeakShell() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlopeSpeakShell() {
    val context = LocalContext.current
    val audio = remember { requireNotNull(context.getSystemService(AudioManager::class.java)) }
    val notifications = remember { requireNotNull(context.getSystemService(NotificationManager::class.java)) }
    var mode by rememberSaveable { mutableStateOf(Mode.Leisure.name) }
    var page by rememberSaveable { mutableStateOf("Home") }
    var outputs by remember { mutableStateOf(bluetoothOutputs(audio)) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val speechPrefs = remember { context.getSharedPreferences("speech_settings", android.content.Context.MODE_PRIVATE) }
    var speechGain by remember { mutableIntStateOf(
        if (speechPrefs.contains("speech_gain_v2")) SpeechGain.percent(speechPrefs.getInt("speech_gain_v2", SpeechGain.DEFAULT_PERCENT))
        else SpeechGain.migrateLegacy(if (speechPrefs.contains("speech_gain_percent")) speechPrefs.getInt("speech_gain_percent", 100) else null)) }
    var voiceLabel by remember { mutableStateOf(VoiceSettings.label(context)) }
    var voicePickerOpen by remember { mutableStateOf(false) }
    var notificationAccess by remember { mutableStateOf(false) }
    var canPost by remember { mutableStateOf(false) }
    var quiet by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canPost = it }
    val state = ShellState(if (ReaderState.armed) ReaderState.mode else Mode.valueOf(mode))
    val scroll = rememberScrollState()
    LaunchedEffect(page) {
        scroll.scrollTo(0)

    }
    LaunchedEffect(Unit) {
        RuleStore.load(context)
        while (true) {
            outputs = bluetoothOutputs(audio)

            if (ReaderState.armed) selected = ReaderState.deviceId
            else if (outputs.none { it.id == selected }) selected = null
            if (selected == null && !ReaderState.armed) {
                selected = HeadsetSetup.choose(outputs.map { it.id }, outputs.filter { HeadsetSetup.preferred(context, it) }.map { it.id })
            }
            notificationAccess = notifications.isNotificationListenerAccessGranted(
                ComponentName(context, ProbeListener::class.java))
            canPost = notifications.areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED)
            quiet = !audioContextAllowed(audio, notifications)
            delay(500)
        }
    }
    fun cancel() {
        context.stopService(Intent(context, ProbeAudioService::class.java))
        ProbeState.result = "Test cancelled"
        ProbeState.route = "No active test route"
    }
    fun start(delayed: Boolean) {
        val device = selected ?: return
        if (!canPost || quiet || ProbeState.busy || ReaderState.armed) return
        runCatching { ProbeAudioService.start(context, device, delayed, speechGain) }
            .onFailure { ProbeState.result = "Could not start speech test" }
    }
    Scaffold(
        topBar = { TopAppBar(title = {
            Column {
                Text("SlopeSpeak", fontWeight = FontWeight.Bold)
                Text("HELMET ANNOUNCEMENTS", style = MaterialTheme.typography.labelSmall)
            }
        }) },
        bottomBar = {
            NavigationBar {
                listOf("Home", "Rules", "Diagnostics").forEach { label ->
                    NavigationBarItem(selected = page == label, onClick = { page = label },
                        icon = { Text(when(label) { "Home" -> "⌂"; "Rules" -> "≡"; else -> "ⓘ" }) },
                        label = { Text(label) })
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (page) {
                "Home" -> {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(when {
                                ReaderState.realEnabled -> "Announcements on"
                                ReaderState.armed -> "Starting ride"
                                else -> "Announcements off"
                            }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(ReaderState.status)
                            if (!ReaderState.armed) {
                                val verified = outputs.any { it.id == selected && HeadsetSetup.preferred(context, it) }
                                Text(if (verified) "Ready to ride." else
                                    "Choose your headset, then start your ride.")
                                Button(onClick = {
                                    val device = selected
                                    if (device != null) runCatching {
                                        ReaderService.start(context, device, state.mode, speechGain)
                                    }.onFailure { ReaderState.status = "Cannot start reader session" }
                                }, enabled = Build.VERSION.SDK_INT >= 36 && selected != null && canPost &&
                                    notificationAccess && ProbeState.listenerConnected && !quiet && !ProbeState.busy && RuleStore.valid,
                                    modifier = Modifier.fillMaxWidth()) { Text("Start ride") }
                                if (Build.VERSION.SDK_INT < 36) Text("Reader requires Android 16 or newer. Play a sample in Diagnostics.")
                                if (!notificationAccess) OutlinedButton(onClick = { page = "Diagnostics" },
                                    modifier = Modifier.fillMaxWidth()) { Text("Set up notification access") }
                            } else {
                                Button(onClick = { ReaderState.stop?.invoke("Reader stopped") },
                                    modifier = Modifier.fillMaxWidth()) { Text("Stop ride") }
                                Text("${ReaderState.announced} played • ${ReaderState.received} received")
                                Text(ReaderState.lastDecision, style = MaterialTheme.typography.bodySmall)
                                Text("Stops after eight hours, on disconnect, or from Quick Settings.")
                            }
                        }
                    }
                    Text("Mode", style = MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Mode.entries.forEach { next ->
                            FilterChip(selected = state.mode == next,
                                onClick = { if (ProbeState.busy) cancel(); ReaderState.changeMode?.invoke(next); mode = state.selectMode(next).mode.name },
                                label = { Text(next.name) }, modifier = Modifier.weight(1f))
                        }
                    }
                    Text("Mode: ${state.mode.name}")
                    Text("Headset", style = MaterialTheme.typography.titleLarge)
                    if (outputs.isEmpty()) Text("Connect your helmet headphones.")
                    if (outputs.isEmpty()) StatusCard("Audio output", "No Bluetooth media output connected")
                    outputs.forEach { device ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadioButton(selected = selected == device.id, enabled = !ReaderState.armed, onClick = {
                                if (ProbeState.busy) cancel()
                                selected = device.id
                            })
                            Text(device.productName.toString(), modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                    if (!canPost) {
                        OutlinedButton(onClick = {
                            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Allow notifications") }
                        Text("Keeps the ride status and Stop action visible.")
                    }
                    Text("Speech volume: ${speechGain}%", style = MaterialTheme.typography.titleMedium)
                    Slider(value = speechGain.toFloat(),
                        onValueChange = { value ->
                            val next = SpeechGain.percent(value.roundToInt())
                            if (next != speechGain) {
                                speechGain = next
                                speechPrefs.edit().putInt("speech_gain_v2", next).apply()
                            }
                        },
                        valueRange = SpeechGain.MIN_PERCENT.toFloat()..SpeechGain.MAX_PERCENT.toFloat(),
                        steps = SpeechGain.SLIDER_STEPS, enabled = !ProbeState.busy && !ReaderState.armed,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Speech volume" })
                    Text("Above 100% boosts speech with peak limiting. Start low and increase gradually. Music and system volume stay unchanged.")
                    OutlinedButton(onClick = { voicePickerOpen = true }, enabled = !ReaderState.armed && !ProbeState.busy,
                        modifier = Modifier.fillMaxWidth()) { Text("Voice: $voiceLabel") }
                    if (quiet) Text("Announcements require normal ringer, no call and Do Not Disturb off.")
                    if (!ReaderState.armed && outputs.any { it.id == selected && HeadsetSetup.preferred(context, it) }) {
                        OutlinedButton(onClick = {
                            HeadsetSetup.forget(context)
                            selected = null
                        }, modifier = Modifier.fillMaxWidth()) { Text("Forget preferred headset") }
                    }
                }
                "Rules" -> {
                    RuleEditor(notificationAccess)
                }
                else -> {
                    Text("Diagnostics", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = {
                        val report = buildString {
                            appendLine("SlopeSpeak ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                            appendLine("Android API ${Build.VERSION.SDK_INT}")
                            appendLine("Notification access: $notificationAccess; connected: ${ProbeState.listenerConnected}; can post: $canPost")
                            appendLine("Audio context allowed: ${!quiet}; Bluetooth outputs: ${outputs.size}; selected: ${selected != null}")
                            appendLine("Selected headset remembered: ${outputs.any { it.id == selected && HeadsetSetup.preferred(context, it) }}")
                            appendLine("Session: ${ReaderState.status}; armed: ${ReaderState.armed}; announcing: ${ReaderState.realEnabled}")
                            appendLine("Mode: ${state.mode.name}; gain: $speechGain%; route: ${ProbeState.route}")
                            appendLine("Last prepared speech: ${ProbeState.appliedGain}")
                            appendLine("Voice preference: $voiceLabel; actual: ${ProbeState.voice}; synthetic test: ${ProbeState.result}")
                            appendLine("Messaging app posts: ${ReaderState.received}; eligible messages: ${ReaderState.messageEligible}; announcements played: ${ReaderState.announced}; suppressed events: ${ReaderState.skipped}; queue: ${ReaderState.queueDepth}; no ID: ${ReaderState.unidentified}")
                            MessageSource.entries.forEach { source ->
                                val count = ReaderState.sourcePosts[source] ?: 0
                                if (count > 0) {
                                    appendLine("${source.label}: $count notification posts")
                                    ReaderState.sourceRejects[source].orEmpty().toSortedMap().forEach { (reason, n) ->
                                        appendLine("  $reason: $n")
                                    }
                                }
                            }
                            val otherPosts = ReaderState.sourcePosts.filterKeys { it !in MessageSource.entries }.values.sum()
                            appendLine("Other messaging app posts: $otherPosts")
                            appendLine("Last notification decision: ${ReaderState.lastDecision}")
                            ReaderState.reasons.toSortedMap().forEach { (reason, count) -> appendLine("$reason: $count") }
                            appendLine("Lift announcements queued: ${ReaderState.mountainQueued}")
                            val pollAge = if (ReaderState.liftFeedLastSuccess == 0L) "never"
                                else "${(android.os.SystemClock.elapsedRealtime() - ReaderState.liftFeedLastSuccess).coerceAtLeast(0) / 1000}s ago"
                            appendLine("WB live feed: ${ReaderState.liftFeedStatus}; ${ReaderState.liftFeedPolls} accepted polls; last success $pollAge; ${ReaderState.liftFeedTransitions} selected transitions; interval ${RuleStore.mountain.pollInterval.label}")
                            appendLine("WB live lift feed mode: ${RuleStore.mountain.modes[MountainSource.Direct]?.label ?: "Off"}")
                            MessageSource.entries.forEach { source ->
                                val policy = RuleStore.policy(source)
                                appendLine("${source.label}: ${if (policy.enabled) policy.style.label else "Ignore"}; announce group: ${policy.announceGroup}")
                            }
                            appendLine("Additional configured apps: ${RuleStore.configured.count { it !in MessageSource.entries }}; enabled: ${RuleStore.configured.count { it !in MessageSource.entries && RuleStore.policy(it).enabled }}")
                        }
                        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("SlopeSpeak diagnostics", report))
                        android.widget.Toast.makeText(context, "Diagnostics copied", android.widget.Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Copy diagnostics") }
                    Text("Copies status and counters only, not messages, chat names or device identifiers.")
                    StatusCard("Notification access", when {
                        !notificationAccess -> "Not granted"
                        !ProbeState.listenerConnected -> "Granted, waiting for listener"
                        else -> "Granted and connected"
                    })
                    Text("Android grants broad notification access. During a confirmed ride, source discovery keeps only an app label and package in memory. Newly detected apps are ignored until you enable them. Recent conversation titles and IDs remain in memory; only your chosen app settings and chat overrides are saved. Message text and audio are not saved.")
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth()) { Text("Open notification access settings") }
                    Button(onClick = {
                        notifications.createNotificationChannel(NotificationChannel("listener-probe",
                            "Listener test", NotificationManager.IMPORTANCE_DEFAULT))
                        notifications.notify(ProbeListener.PROBE_ID, Notification.Builder(context, "listener-probe")
                            .setSmallIcon(R.drawable.ic_slopespeak).setContentTitle("SlopeSpeak synthetic notification")
                            .setContentText("Harmless listener test").setAutoCancel(true).build())
                    }, enabled = notificationAccess && ProbeState.listenerConnected && canPost,
                        modifier = Modifier.fillMaxWidth()) { Text("Send test notification") }
                    StatusCard("Synthetic notifications received", ProbeState.probeReceived.toString())
                    val ready = selected != null && canPost && !quiet && !ProbeState.busy && !ReaderState.armed
                    Button(onClick = { start(false) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                        Text("Play sample")
                    }
                    OutlinedButton(onClick = { start(true) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                        Text("Play sample in 10 seconds")
                    }
                    if (ProbeState.busy) Button(onClick = { cancel() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Stop test")
                    }
                    if (quiet) Text("Announcements require normal ringer, no call and Do Not Disturb off.")
                    StatusCard("Audio route", ProbeState.route)
                    StatusCard("Text-to-speech", ProbeState.voice)
                    StatusCard("Last prepared speech gain", ProbeState.appliedGain)
                    StatusCard("Last test", ProbeState.result)
                    StatusCard("Reader session", ReaderState.status)
                    StatusCard("Messaging app posts", "${ReaderState.received} posts · ${ReaderState.messageEligible} eligible messages")
                    StatusCard("Lift announcements queued", ReaderState.mountainQueued.toString())
                    StatusCard("Last notification decision", ReaderState.lastDecision)
                    StatusCard("Queue", "${ReaderState.queueDepth} waiting")
                    StatusCard("Announcements", "${ReaderState.announced} played · ${ReaderState.skipped} suppressed")
                    StatusCard("Notifications without a taggable ID", ReaderState.unidentified.toString())
                    StatusCard("WB live lift feed", "${ReaderState.liftFeedStatus}; ${ReaderState.liftFeedPolls} accepted polls; ${ReaderState.liftFeedTransitions} selected transitions")
                    StatusCard("Build", "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                }
            }
        }
    }
    if (voicePickerOpen) VoicePicker(
        onDismiss = { voicePickerOpen = false },
        onSelected = { voiceLabel = VoiceSettings.label(context) }
    )
}

@Composable
private fun StatusCard(title: String, status: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(status, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
