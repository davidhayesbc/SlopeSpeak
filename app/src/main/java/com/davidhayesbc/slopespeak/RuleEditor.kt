package com.davidhayesbc.slopespeak

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun RuleEditor(notificationAccess: Boolean) {
    val context = LocalContext.current
    Text("Rules", style = MaterialTheme.typography.headlineMedium)
    Text("Add one conversation at a time. Have someone send you a harmless test message in that app while discovery is active. Only its Android conversation ID and title are observed.")
    if (ReaderState.armed) Text("Stop the reader before editing rules.")
    if (!notificationAccess || !ProbeState.listenerConnected) Text("Enable notification access in Diagnostics first.")
    MessageSource.entries.forEach { source ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(source.label, style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { ReaderState.discover(source) },
                    enabled = Build.VERSION.SDK_INT >= 36 && notificationAccess && ProbeState.listenerConnected && !ReaderState.armed,
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (ReaderState.discovery == source) "Discovering…" else "Discover conversation")
                }
                if (ReaderState.discovery == source) {
                    Text("Waiting for an incoming conversation notification (60 seconds).")
                    ReaderState.candidates.forEach { candidate ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(candidate.alias, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                if (RuleStore.rules.none { it.key == candidate.key })
                                    RuleStore.update(context, ConversationRule(candidate.key, candidate.alias))
                                ReaderState.endDiscovery()
                            }) { Text("Add") }
                        }
                    }
                    TextButton(onClick = { ReaderState.endDiscovery() }) { Text("Cancel discovery") }
                    Text(ReaderState.status, style = MaterialTheme.typography.bodySmall)
                }
                RuleStore.rules.filter { it.key.source == source }.forEach { rule ->
                    RuleRow(rule, enabled = !ReaderState.armed,
                        update = { RuleStore.update(context, it) },
                        remove = { RuleStore.remove(context, rule.key) })
                    HorizontalDivider()
                }
            }
        }
    }
    Text("Mountain alerts and additional sources follow in M2.", style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun RuleRow(rule: ConversationRule, enabled: Boolean, update: (ConversationRule) -> Unit, remove: () -> Unit) {
    var modeMenu by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }
    Text(rule.alias, style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            OutlinedButton(onClick = { modeMenu = true }, enabled = enabled) { Text(rule.mode.label) }
            DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                RuleMode.entries.forEach { mode ->
                    DropdownMenuItem(text = { Text(mode.label) }, onClick = {
                        update(rule.copy(mode = mode)); modeMenu = false
                    })
                }
            }
        }
        Box {
            OutlinedButton(onClick = { styleMenu = true }, enabled = enabled) { Text(rule.style.label) }
            DropdownMenu(expanded = styleMenu, onDismissRequest = { styleMenu = false }) {
                ReadStyle.entries.forEach { style ->
                    DropdownMenuItem(text = { Text(style.label) }, onClick = {
                        update(rule.copy(style = style)); styleMenu = false
                    })
                }
            }
        }
    }
    TextButton(onClick = remove, enabled = enabled) { Text("Remove") }
}
