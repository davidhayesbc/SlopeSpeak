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
    Text("Mountain alerts", style = MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("WB live lift feed", style = MaterialTheme.typography.titleMedium)
            Text("Checks only during a ride. Use with feed-provider permission.",
                style = MaterialTheme.typography.bodySmall)
            Choice((policy.modes[MountainSource.Direct] ?: RuleMode.Off).label, RuleMode.entries.map { it.label }) { value ->
                RuleStore.updateMountain(context, policy.copy(modes =
                    mapOf(MountainSource.Direct to RuleMode.entries.first { it.label == value })))
            }
            Text(ReaderState.liftFeedStatus, style = MaterialTheme.typography.bodySmall)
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
    Text("For WB operations texts, use the SMS or WhatsApp rules. Check Diagnostics; follow actual lift signs and patrol guidance.")
}
@Composable
private fun MountainCheck(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked,
        role = Role.Checkbox, onValueChange = onChecked), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.weight(1f))
    }
}
