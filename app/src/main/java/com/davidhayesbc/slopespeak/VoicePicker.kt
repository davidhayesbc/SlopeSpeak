package com.davidhayesbc.slopespeak

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Only enumerate voices when the rider explicitly opens the picker. */
@Composable
fun VoicePicker(onDismiss: () -> Unit, onSelected: () -> Unit, sampleReady: Boolean, onSample: () -> Unit) {
    val context = LocalContext.current
    var choices by remember { mutableStateOf<List<VoiceChoice>?>(null) }
    var selected by remember { mutableStateOf(VoiceSettings.preferred(context)) }
    val enabled = !ReaderState.armed && !ProbeState.busy
    DisposableEffect(Unit) {
        var disposed = false
        var engine: TextToSpeech? = null
        val handler = Handler(Looper.getMainLooper())
        try {
            engine = TextToSpeech(context.applicationContext) { status ->
                handler.post {
                    if (!disposed) choices = if (status == TextToSpeech.SUCCESS) {
                        runCatching { engine?.let(VoiceSettings::choices).orEmpty() }.getOrDefault(emptyList())
                    } else emptyList()
                }
            }
        } catch (_: Exception) { choices = emptyList() }
        onDispose {
            disposed = true
            runCatching { engine?.shutdown() }
        }
    }
    fun choose(choice: VoiceChoice?) {
        if (!enabled) return
        selected = choice?.option?.name
        VoiceSettings.select(context, choice)
        onSelected()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose offline voice") },
        text = {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Installed English voices only. Automatic prefers your locale and voice quality.",
                    style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadioButton(selected = selected == null, enabled = enabled, onClick = { choose(null) })
                    Text("Automatic", modifier = Modifier.padding(top = 12.dp))
                }
                when {
                    choices == null -> Text("Loading installed voices...")
                    choices.isNullOrEmpty() -> Text("No installed offline English voices found. Check Android text-to-speech settings.")
                    else -> choices.orEmpty().forEach { choice ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadioButton(selected = selected == choice.option.name, enabled = enabled, onClick = { choose(choice) })
                            Text(choice.label, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                }
                if (selected != null && choices != null && choices.orEmpty().none { it.option.name == selected }) {
                    Text("Saved voice unavailable. An installed offline voice will be used if available.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = onSample, enabled = enabled && sampleReady) { Text("Play sample") }
        }
    )
}