package com.davidhayesbc.slopespeak

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun MountainEditor() {
    val context = LocalContext.current
    val policy = RuleStore.mountain
    Text("Mountain sources", style = MaterialTheme.typography.titleLarge)
    Text("Choose a live feed or notifications from mountain apps. All sources start off.")
    MountainSource.entries.forEach { source ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(source.label, style = MaterialTheme.typography.titleMedium)
                if (source == MountainSource.Direct) {
                    Text("Use only with feed-provider permission. Checks during a verified ride; no chat data sent.",
                        style = MaterialTheme.typography.bodySmall)
                    Text(ReaderState.liftFeedStatus, style = MaterialTheme.typography.bodySmall)
                }
                Choice((policy.modes[source] ?: RuleMode.Off).label, RuleMode.entries.map { it.label }) { value ->
                    RuleStore.updateMountain(context, policy.copy(modes =
                        policy.modes + (source to RuleMode.entries.first { it.label == value })))
                }
            }
        }
    }
    if ((policy.modes[MountainSource.Direct] ?: RuleMode.Off) != RuleMode.Off) {
        Text("Live feed polling interval", style = MaterialTheme.typography.titleMedium)
        Choice(policy.pollInterval.label, LiftPollInterval.entries.map { it.label }) { value ->
            RuleStore.updateMountain(context, policy.copy(
                pollInterval = LiftPollInterval.entries.first { it.label == value }))
        }
        Text("First snapshot is silent. Connection failures retry more slowly.", style = MaterialTheme.typography.bodySmall)
    }
    Text("Alert types", style = MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            OperationsKind.entries.forEach { kind ->
                MountainCheck(kind.label, kind in policy.operations) { enabled ->
                    RuleStore.updateMountain(context, policy.copy(operations =
                        if (enabled) policy.operations + kind else policy.operations - kind))
                }
            }
            LiftStatus.entries.forEach { status ->
                MountainCheck(status.label, status in policy.statuses) { enabled ->
                    RuleStore.updateMountain(context, policy.copy(statuses =
                        if (enabled) policy.statuses + status else policy.statuses - status))
                }
            }
        }
    }
    Text("Whistler Blackcomb alpine lifts", style = MaterialTheme.typography.titleLarge)
    Text("Choose which lift reports to hear. Live feed announces changes only, not an initial list of open lifts.")
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { RuleStore.updateMountain(context, policy.copy(lifts = AlpineLift.entries.toSet())) }) {
                    Text("Select all")
                }
                TextButton(onClick = { RuleStore.updateMountain(context, policy.copy(lifts = emptySet())) }) {
                    Text("Clear all")
                }
            }
            AlpineLift.entries.forEach { lift ->
                MountainCheck(lift.label, lift in policy.lifts) { enabled ->
                    RuleStore.updateMountain(context, policy.copy(lifts =
                        if (enabled) policy.lifts + lift else policy.lifts - lift))
                }
            }
        }
    }
    Text("Optional mountain-app pushes still depend on Android delivery. For WB text messages, tag the verified conversation in Chats. Check Diagnostics; follow actual lift signs and patrol guidance.")
}
@Composable
private fun MountainCheck(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked,
        role = Role.Checkbox, onValueChange = onChecked), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.weight(1f))
    }
}
