package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.FamilySpace
import com.example.system.SchoolScheduleEvaluator
import com.example.system.UsageDistractionSummary
import com.example.system.UsageStatsHelper

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ParentScheduleAndControlsCard(
    family: FamilySpace,
    usageSummary: UsageDistractionSummary,
    onSaveSchedule: (
        startMin: Int,
        endMin: Int,
        daysMask: Int,
        autoLock: Boolean,
        studyMin: Int,
        breakMin: Int
    ) -> Unit,
    onRequestToggleParentalControl: (targetEnabled: Boolean) -> Unit,
    onToggleRemoteStudyLock: (Boolean) -> Unit,
    onUpdateParentPin: (String) -> Unit,
    onRefreshUsageStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var startMin by remember(family.schoolStartMinutes) { mutableIntStateOf(family.schoolStartMinutes) }
    var endMin by remember(family.schoolEndMinutes) { mutableIntStateOf(family.schoolEndMinutes) }
    var daysMask by remember(family.schoolDaysMask) { mutableIntStateOf(family.schoolDaysMask) }
    var autoLock by remember(family.autoLockDuringSchool) { mutableStateOf(family.autoLockDuringSchool) }
    var studyMin by remember(family.defaultStudyMinutes) { mutableIntStateOf(family.defaultStudyMinutes) }
    var breakMin by remember(family.defaultBreakMinutes) { mutableIntStateOf(family.defaultBreakMinutes) }

    var pickingStartTime by remember { mutableStateOf(false) }
    var pickingEndTime by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = "Parental controls",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text("School Hours & Parental Controls", style = MaterialTheme.typography.titleLarge)
            }

            // Parental control mode master switch (requires PIN to turn OFF)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (family.parentalControlEnabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Parental Control Mode", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (family.parentalControlEnabled) {
                                "Active • PIN required to disable restrictions"
                            } else {
                                "Paused • Restrictions and auto-lock disabled"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = family.parentalControlEnabled,
                        onCheckedChange = { onRequestToggleParentalControl(it) },
                        modifier = Modifier.testTag("parental_control_master_switch")
                    )
                }
            }

            // Instant Study Lock override
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Immediate Study Lock", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Lock student workspace remotely right now",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = family.studyLockActive,
                    onCheckedChange = { onToggleRemoteStudyLock(it) },
                    enabled = family.parentalControlEnabled,
                    modifier = Modifier.testTag("remote_study_lock_switch")
                )
            }

            // School Going & Ending Hours
            Text("School Going & Ending Hours", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { pickingStartTime = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_school_start_button")
                ) {
                    Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Start: ${SchoolScheduleEvaluator.formatMinutes(startMin)}")
                }
                OutlinedButton(
                    onClick = { pickingEndTime = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_school_end_button")
                ) {
                    Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("End: ${SchoolScheduleEvaluator.formatMinutes(endMin)}")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                dayLabels.forEachIndexed { idx, label ->
                    val selected = (daysMask and (1 shl idx)) != 0
                    FilterChip(
                        selected = selected,
                        onClick = {
                            daysMask = daysMask xor (1 shl idx)
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Lock During School Hours", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Triggers Study Lock automatically inside scheduled hours",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoLock, onCheckedChange = { autoLock = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15 to 5, 25 to 5, 45 to 10).forEach { (s, b) ->
                    FilterChip(
                        selected = studyMin == s && breakMin == b,
                        onClick = {
                            studyMin = s
                            breakMin = b
                        },
                        label = { Text("Default ${s}m/${b}m") }
                    )
                }
            }

            Button(
                onClick = { onSaveSchedule(startMin, endMin, daysMask, autoLock, studyMin, breakMin) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_school_schedule_button")
            ) {
                Text("Save School Hours & Timer Defaults")
            }

            // Usage Access Monitoring & Parent PIN Change
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("App-Switch & Usage Alerts", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (usageSummary.hasPermission) {
                            "${usageSummary.otherAppsOpenedCount} other app switches detected in last 2 hours" +
                                if (usageSummary.recentPackageNames.isNotEmpty()) {
                                    " (${usageSummary.recentPackageNames.joinToString(", ")})"
                                } else ""
                        } else {
                            "Enable Android Usage Access to monitor app switching during study blocks."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { UsageStatsHelper.openUsageAccessSettings(context) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (usageSummary.hasPermission) "Usage Settings" else "Enable Usage Access")
                        }
                        if (usageSummary.hasPermission) {
                            TextButton(
                                onClick = onRefreshUsageStats,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Refresh")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showChangePinDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("change_parent_pin_button")
            ) {
                Icon(Icons.Filled.Pin, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Change Parent PIN")
            }
        }
    }

    if (pickingStartTime) {
        ScheduleTimePickerDialog(
            title = "School Start Time",
            initialMinutes = startMin,
            onDismiss = { pickingStartTime = false },
            onConfirm = {
                startMin = it
                pickingStartTime = false
            }
        )
    }

    if (pickingEndTime) {
        ScheduleTimePickerDialog(
            title = "School Ending Time",
            initialMinutes = endMin,
            onDismiss = { pickingEndTime = false },
            onConfirm = {
                endMin = it
                pickingEndTime = false
            }
        )
    }

    if (showChangePinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Update Parent PIN") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("New 4–8 Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateParentPin(newPin)
                        showChangePinDialog = false
                    },
                    enabled = newPin.length >= 4,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangePinDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTimePickerDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            Button(
                onClick = { onConfirm(state.hour * 60 + state.minute) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Set Time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
