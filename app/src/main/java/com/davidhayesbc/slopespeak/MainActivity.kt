package com.davidhayesbc.slopespeak

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
    var mode by rememberSaveable { mutableStateOf(Mode.Leisure.name) }
    var page by rememberSaveable { mutableStateOf("Home") }
    val state = ShellState(Mode.valueOf(mode))

    Scaffold(
        topBar = { TopAppBar(title = {
            Column {
                Text("SlopeSpeak", fontWeight = FontWeight.Bold)
                Text("SHELL PREVIEW", style = MaterialTheme.typography.labelSmall)
            }
        }) },
        bottomBar = {
            NavigationBar {
                listOf("Home", "Rules", "Diagnostics").forEach { label ->
                    NavigationBarItem(
                        selected = page == label,
                        onClick = { page = label },
                        icon = { Text(when(label) { "Home" -> "◉"; "Rules" -> "☷"; else -> "ⓘ" }) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (page) {
                "Home" -> {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Announcements off", style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold)
                            Text("No notification or audio access in this shell.")
                            Button(onClick = {}, enabled = state.announcementsAvailable, modifier = Modifier.fillMaxWidth()) {
                                Text("Arm reader")
                            }
                        }
                    }
                    Text("Mode", style = MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Mode.entries.forEach { next ->
                            FilterChip(
                                selected = state.mode == next,
                                onClick = { mode = state.selectMode(next).mode.name },
                                label = { Text(next.name) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text("Mode preview: ${state.mode.name}")
                    Text("Work mode will allow selected work conversations. Actual rules arrive in a later milestone.")
                    StatusCard("Audio output", "Not configured")
                }
                "Rules" -> {
                    Text("Rules", style = MaterialTheme.typography.headlineMedium)
                    Text("Choose which conversations and mountain alerts are spoken in each mode.")
                    listOf("WhatsApp", "Messenger", "SMS / RCS", "Mountain alerts").forEach {
                        StatusCard(it, "Not configured")
                    }
                    Text("Rule processing is not active in this shell.")
                }
                else -> {
                    Text("Diagnostics", style = MaterialTheme.typography.headlineMedium)
                    StatusCard("Notification access", "Not requested")
                    StatusCard("Audio route", "Not tested")
                    StatusCard("Text-to-speech", "Not implemented")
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
