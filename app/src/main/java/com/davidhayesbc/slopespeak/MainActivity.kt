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
    var speechGain by remember { mutableIntStateOf(SpeechGain.percent(
        speechPrefs.getInt("speech_gain_percent", SpeechGain.DEFAULT_PERCENT))) }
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

            if (outputs.none { it.id == selected }) selected = null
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
                Text("M1 · READER PREVIEW", style = MaterialTheme.typography.labelSmall)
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
                                ReaderState.armed -> "Test-only session"
                                else -> "Announcements off"
                            }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(ReaderState.status)
                            if (!ReaderState.armed) {
                                Text("Choose a headset below. Enable notification access in Diagnostics. The reader starts with a locked-screen test, not real messages.")
                                Button(onClick = {
                                    val device = selected
                                    if (device != null) runCatching {
                                        ReaderService.start(context, device, state.mode, speechGain)
                                    }.onFailure { ReaderState.status = "Cannot start reader session" }
                                }, enabled = Build.VERSION.SDK_INT >= 36 && selected != null && canPost &&
                                    notificationAccess && ProbeState.listenerConnected && !quiet && !ProbeState.busy && RuleStore.valid,
                                    modifier = Modifier.fillMaxWidth()) { Text("Arm reader") }
                                if (Build.VERSION.SDK_INT < 36) Text("Reader requires Android 16 or newer; headset tests remain available.")
                                if (!notificationAccess) OutlinedButton(onClick = { page = "Diagnostics" },
                                    modifier = Modifier.fillMaxWidth()) { Text("Set up notification access") }
                            } else {
                                Button(onClick = { ReaderState.stop?.invoke("Reader stopped") },
                                    modifier = Modifier.fillMaxWidth()) { Text("Stop reader") }
                                if (!ReaderState.realEnabled) {
                                    OutlinedButton(onClick = { ReaderState.scheduleProbe?.invoke() },
                                        enabled = !ReaderState.busy, modifier = Modifier.fillMaxWidth()) {
                                        Text("Test notification in 10 seconds")
                                    }
                                    if (ReaderState.gatePassed) {
                                        Text("Only continue if the locked test played in your selected headset. Android routing can change suddenly. For private text, test disconnect during harmless speech first.")
                                        Button(onClick = { ReaderState.confirmGate?.invoke() },
                                            enabled = !ReaderState.busy, modifier = Modifier.fillMaxWidth()) {
                                            Text("I heard it — enable notifications")
                                        }
                                    }
                                }
                                Text("Session expires after two hours. Stop anytime from Quick Settings or the notification.")
                            }
                        }
                    }
                    Text("Mode", style = MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Mode.entries.forEach { next ->
                            FilterChip(selected = state.mode == next,
                                onClick = { if (ProbeState.busy) cancel(); if (ReaderState.armed && next != ReaderState.mode) ReaderState.stop?.invoke("Mode changed; re-arm reader"); mode = state.selectMode(next).mode.name },
                                label = { Text(next.name) }, modifier = Modifier.weight(1f))
                        }
                    }
                    Text("Mode: ${state.mode.name}")
                    Text("Headset check", style = MaterialTheme.typography.titleLarge)
                    Text("Connect your helmet headphones, then select the output. The test uses a harmless phrase, not a message.")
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
                        }, modifier = Modifier.fillMaxWidth()) { Text("Allow test notifications") }
                        Text("Permission keeps the short test and its Stop action visible.")
                    }
                    Text("Speech volume: ${speechGain}%", style = MaterialTheme.typography.titleMedium)
                    Slider(value = speechGain.toFloat(),
                        onValueChange = { value ->
                            val next = SpeechGain.percent(value.roundToInt())
                            if (next != speechGain) {
                                speechGain = next
                                speechPrefs.edit().putInt("speech_gain_percent", next).apply()
                            }
                        },
                        valueRange = SpeechGain.MIN_PERCENT.toFloat()..SpeechGain.MAX_PERCENT.toFloat(),
                        steps = 8, enabled = !ProbeState.busy && !ReaderState.armed,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Speech volume" })
                    Text("Changes SlopeSpeak only; music and system volume stay unchanged.")
                    val ready = selected != null && canPost && !quiet && !ProbeState.busy && !ReaderState.armed
                    Button(onClick = { start(false) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                        Text("Test headset now")
                    }
                    OutlinedButton(onClick = { start(true) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                        Text("Test in 10 seconds")
                    }
                    if (ProbeState.busy) Button(onClick = { cancel() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Stop test")
                    }
                    if (quiet) Text("Test paused: normal ringer, no call and Do Not Disturb off required.")
                    StatusCard("Last test", ProbeState.result)
                    Text("Use the delayed test to lock the screen while stationary. Try with music playing, then disconnect the headset. Headset checks always use synthetic speech.")
                }
                "Rules" -> {
                    RuleEditor(notificationAccess)
                }
                else -> {
                    Text("Diagnostics", style = MaterialTheme.typography.headlineMedium)
                    StatusCard("Notification access", when {
                        !notificationAccess -> "Not granted"
                        !ProbeState.listenerConnected -> "Granted, waiting for listener"
                        else -> "Granted and connected"
                    })
                    Text("Android grants broad notification access. During a confirmed session, enabled message apps use your default rules. Recent conversation titles and IDs remain in memory; only your chosen overrides are saved. Message text and audio are not saved.")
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
                    StatusCard("Audio route", ProbeState.route)
                    StatusCard("Text-to-speech", ProbeState.voice)
                    StatusCard("Last test", ProbeState.result)
                    StatusCard("Reader session", ReaderState.status)
                    StatusCard("Queue", "${ReaderState.queueDepth} waiting")
                    StatusCard("Announcements", "${ReaderState.announced} played · ${ReaderState.skipped} suppressed")
                    StatusCard("Notifications without a taggable ID", ReaderState.unidentified.toString())
                    StatusCard("Network", "No Internet permission")
                    StatusCard("Build", "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                }
            }
        }
    }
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
