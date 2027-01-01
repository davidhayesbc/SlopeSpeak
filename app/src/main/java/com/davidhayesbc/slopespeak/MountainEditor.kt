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
    Text("Mountain notifications", style = MaterialTheme.typography.titleLarge)
    Text("Opt in to alerts posted by your mountain apps. No polling or Internet access. Enable alerts in the source app first.")
    MountainSource.entries.forEach { source ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(source.label, style = MaterialTheme.typography.titleMedium)
                Choice((policy.modes[source] ?: RuleMode.Off).label, RuleMode.entries.map { it.label }) { value ->
                    RuleStore.updateMountain(context, policy.copy(modes =
                        policy.modes + (source to RuleMode.entries.first { it.label == value })))
                }
            }
        }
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
    Text("Choose which lift reports to hear. These are explicit notifications, not a live lift-status feed.")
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
    Text("Supported app packages are verified; actual Android push delivery and formats still need phone testing. Unknown formats are ignored; check Diagnostics. For WB text messages, tag the verified conversation in Chats.")
}
@Composable
private fun MountainCheck(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked,
        role = Role.Checkbox, onValueChange = onChecked), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.weight(1f))
    }
}
