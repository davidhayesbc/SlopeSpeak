package com.davidhayesbc.slopespeak

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp

@Composable
fun RuleEditor(notificationAccess: Boolean) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var section by rememberSaveable { mutableStateOf("Apps") }
    var chatSearch by remember { mutableStateOf("") } // Search terms are private, never persisted.
    var groupsOnly by remember { mutableStateOf(false) }
    Text("Rules", style = MaterialTheme.typography.headlineMedium)
    Text("Set a default once for each app. Tag conversations only when you need an exception.")
    if (!RuleStore.valid) {
        Text("Rules could not be loaded or saved. Reading is disabled.")
        return
    }
    if (!notificationAccess || !ProbeState.listenerConnected) Text("Enable notification access in Diagnostics to receive messages.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("Apps", "Chats", "Tags").forEach { name ->
            FilterChip(selected = section == name, onClick = { focusManager.clearFocus(); section = name },
                label = { Text(name) }, modifier = Modifier.weight(1f))
        }
    }
    FilterChip(selected = section == "Mountain", onClick = { focusManager.clearFocus(); section = "Mountain" },
        label = { Text("Mountain alerts") }, modifier = Modifier.fillMaxWidth())
    when (section) {
        "Mountain" -> MountainEditor()
        "Apps" -> {
            Text("Messaging apps", style = MaterialTheme.typography.titleLarge)
            Text("Installed apps and other apps that send conversation notifications. New sources are ignored until enabled.")
            LaunchedEffect(Unit) { SourceDiscovery.refreshInstalled(context) }
            TextButton(onClick = { SourceDiscovery.refreshInstalled(context) }) { Text("Refresh installed apps") }
            val sources = SourceDiscovery.visible(RuleStore.configured)
            if (sources.isEmpty()) Text("No messaging apps detected yet. Receive a message during an active ride to discover other apps.")
            sources.forEach { source ->
                val policy = RuleStore.policy(source)
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(source.label, style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            source in SourceDiscovery.installed -> "Installed messaging app"
                            source in SourceDiscovery.observed -> "Detected conversation notifications"
                            else -> "Saved app (not currently detected)"
                        }, style = MaterialTheme.typography.bodySmall)
                        if (MessageSource.fromPackage(source.pkg) == null && source.label != source.pkg)
                            Text(source.pkg, style = MaterialTheme.typography.bodySmall)
                        Choice(
                            if (policy.enabled) policy.style.label else "Ignore",
                            listOf("Ignore") + ReadStyle.entries.map { it.label }, description = "Reading policy for ${source.label}"
                        ) { choice ->
                            val style = ReadStyle.entries.firstOrNull { it.label == choice }
                            RuleStore.updateApp(context, source,
                                if (style == null) policy.copy(enabled = false) else policy.copy(enabled = true, style = style))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Announce group name", modifier = Modifier.weight(1f))
                            Switch(checked = policy.announceGroup, enabled = policy.enabled,
                                onCheckedChange = { RuleStore.updateApp(context, source, policy.copy(announceGroup = it)) },
                                modifier = Modifier.semantics { contentDescription = "Announce group name for ${source.label}" })
                        }
                        Text("For Sender only or Short message. Brief remains app-only.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        "Chats" -> {
            Text("Recent conversations", style = MaterialTheme.typography.titleLarge)
            Text("New eligible messages appear automatically while announcements are on. Only tags and custom overrides are saved.")
            val recent = ReaderState.recent.asReversed()
            val saved = RuleStore.rules
            if (recent.isEmpty() && saved.isEmpty()) {
                Text("No conversations yet. Start the reader and receive a message; no discovery step needed.")
            }
            val allEntries = (recent + saved.map { Candidate(it.key, it.alias, it.isGroup) }).distinctBy { it.key }
            OutlinedTextField(value = chatSearch, onValueChange = { chatSearch = it },
                label = { Text("Find group or chat") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Find group or chat" })
            FilterChip(selected = groupsOnly, onClick = { groupsOnly = !groupsOnly }, label = { Text("Groups only") })
            val entries = allEntries.filter { candidate ->
                val existing = saved.firstOrNull { it.key == candidate.key }
                val group = candidate.isGroup || existing?.isGroup == true
                (!groupsOnly || group) && ((existing?.alias ?: candidate.alias).contains(chatSearch.trim(), ignoreCase = true)
                    || candidate.key.source.label.contains(chatSearch.trim(), ignoreCase = true))
            }
            if (allEntries.isNotEmpty() && entries.isEmpty()) Text("No matching chats.")
            if (recent.isNotEmpty()) TextButton(onClick = { ReaderState.clearRecent() }) { Text("Clear recent list") }
            entries.forEach { candidate ->
                key(candidate.key) {
                    val existing = saved.firstOrNull { it.key == candidate.key }
                    val tag = existing?.tag
                    val label = tag?.label ?: if (existing == null) "App default" else "Custom"
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(existing?.alias ?: candidate.alias, style = MaterialTheme.typography.titleMedium)
                            Text(if (candidate.isGroup || existing?.isGroup == true) "${candidate.key.source.label} · Group" else candidate.key.source.label,
                                style = MaterialTheme.typography.bodySmall)
                            if (!RuleStore.policy(candidate.key.source).enabled)
                                Text("App ignored", style = MaterialTheme.typography.bodySmall)
                            Choice(label, listOf("App default") + ConversationTag.entries.map { it.label } + "Custom") { value ->
                                if (value == label) return@Choice
                                when (value) {
                                    "App default" -> RuleStore.remove(context, candidate.key)
                                    "Custom" -> RuleStore.update(context, ConversationRule(candidate.key,
                                        existing?.alias ?: candidate.alias, RuleMode.Both,
                                        RuleStore.policy(candidate.key.source).style, isGroup = candidate.isGroup || existing?.isGroup == true))
                                    else -> ConversationTag.entries.firstOrNull { it.label == value }?.let { selected ->
                                        RuleStore.update(context, ConversationRule(candidate.key,
                                            existing?.alias ?: candidate.alias, tag = selected, isGroup = candidate.isGroup || existing?.isGroup == true))
                                    }
                                }
                            }
                            if (existing != null && tag == null) {
                                Choice(existing.mode.label, RuleMode.entries.map { it.label }) { value ->
                                    RuleStore.update(context, existing.copy(mode = RuleMode.entries.first { it.label == value }))
                                }
                                Choice(existing.style.label, ReadStyle.entries.map { it.label }) { value ->
                                    RuleStore.update(context, existing.copy(style = ReadStyle.entries.first { it.label == value }))
                                }
                            }
                        }
                    }
                }
            }
            if (ReaderState.armed) Text("Rule edits cancel pending announcements and take effect on new messages.")
            Text("Only notifications with stable Android conversation IDs can be tagged. Without one, a generic brief alert is allowed only if the app has no conversation overrides.")
        }
        else -> {
            Text("Tag rules", style = MaterialTheme.typography.titleLarge)
            Text("Change a tag once to apply it to every conversation with that tag.")
            ConversationTag.entries.forEach { tag ->
                val policy = RuleStore.tags.getValue(tag)
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tag.label, style = MaterialTheme.typography.titleMedium)
                        when (tag) {
                            ConversationTag.Muted -> Text("Never announces")
                            ConversationTag.Work -> Text("Only in Work mode")
                            ConversationTag.Important -> Choice(policy.mode.label, RuleMode.entries.map { it.label }) { value ->
                                RuleStore.updateTag(context, tag, policy.copy(mode = RuleMode.entries.first { it.label == value }))
                            }
                        }
                        if (tag != ConversationTag.Muted) {
                            Choice(policy.style?.label ?: "Use app default",
                                listOf("Use app default") + ReadStyle.entries.map { it.label }) { value ->
                                RuleStore.updateTag(context, tag,
                                    policy.copy(style = ReadStyle.entries.firstOrNull { it.label == value }))
                            }
                        }
                    }
                }
            }
            Text("A Work tag never announces in Leisure. Muted always wins. App Ignore disables all conversations in that app.")
        }
    }
}

@Composable
internal fun Choice(label: String, options: List<String>, description: String? = null, select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })) {
            Text("$label  ▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { value ->
                DropdownMenuItem(text = { Text(value) }, onClick = { expanded = false; select(value) })
            }
        }
    }
}