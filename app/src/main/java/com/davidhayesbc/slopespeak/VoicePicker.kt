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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Only enumerate voices when the rider explicitly opens the picker. */
@Composable
fun VoicePicker(onDismiss: () -> Unit, onSelected: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var choices by remember { mutableStateOf<List<VoiceChoice>?>(null) }
    var selected by remember { mutableStateOf(VoiceSettings.preferred(context)) }
    var audition by remember { mutableStateOf<VoiceAudition?>(null) }
    var playing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val enabled = !ReaderState.armed && !ProbeState.busy
    DisposableEffect(lifecycle) {
        var disposed = false
        var engine: TextToSpeech? = null
        val handler = Handler(Looper.getMainLooper())
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) audition?.stop()
        }
        lifecycle.addObserver(observer)
        try {
            engine = TextToSpeech(context.applicationContext) { result ->
                handler.post {
                    if (!disposed) {
                        choices = if (result == TextToSpeech.SUCCESS) {
                            runCatching { engine?.let(VoiceSettings::choices).orEmpty() }.getOrDefault(emptyList())
                        } else emptyList()
                        if (result == TextToSpeech.SUCCESS) engine?.let {
                            audition = VoiceAudition(context, it) { active, message ->
                                if (!disposed) { playing = active; status = message }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) { choices = emptyList() }
        onDispose {
            disposed = true
            lifecycle.removeObserver(observer)
            audition?.stop()
            runCatching { engine?.shutdown() }
        }
    }
    LaunchedEffect(enabled) { if (!enabled) audition?.stop() }
    VoicePickerDialog(
        choices = choices,
        selected = selected,
        enabled = enabled,
        sampleAvailable = audition != null,
        playing = playing,
        status = status,
        onChoose = { choice ->
            if (enabled) {
                audition?.stop()
                status = ""
                selected = choice?.option?.name
                VoiceSettings.select(context, choice)
                onSelected()
            }
        },
        onSample = { if (playing) audition?.stop() else audition?.play(selected) },
        onDismiss = { audition?.stop(); onDismiss() }
    )
}

@Composable
internal fun VoicePickerDialog(
    choices: List<VoiceChoice>?,
    selected: String?,
    enabled: Boolean,
    sampleAvailable: Boolean,
    playing: Boolean,
    status: String,
    onChoose: (VoiceChoice?) -> Unit,
    onSample: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose offline voice") },
        text = {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Installed English voices only. Automatic prefers your locale and voice quality.",
                    style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadioButton(selected = selected == null, enabled = enabled, onClick = { onChoose(null) })
                    Text("Automatic", modifier = Modifier.padding(top = 12.dp))
                }
                when {
                    choices == null -> Text("Loading installed voices...")
                    choices.isNullOrEmpty() -> Text("No installed offline English voices found. Check Android text-to-speech settings.")
                    else -> choices.forEach { choice ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadioButton(selected = selected == choice.option.name, enabled = enabled, onClick = { onChoose(choice) })
                            Text(choice.label, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                }
                if (selected != null && choices != null && choices.none { it.option.name == selected }) {
                    Text("Saved voice unavailable. An installed offline voice will be used if available.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text("Sample uses the current media output, even without a headset. Use Diagnostics to check headset routing and speech volume.",
                    style = MaterialTheme.typography.bodySmall)
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = onSample, enabled = playing || (enabled && sampleAvailable && !choices.isNullOrEmpty())) {
                Text(if (playing) "Stop sample" else "Play sample")
            }
        }
    )
}
