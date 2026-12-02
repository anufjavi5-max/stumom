package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.FamilySpace
import com.example.model.Milestone
import com.example.system.ScheduleEvaluation
import com.example.ui.components.ConnectivityAndSchoolBanner
import com.example.ui.components.RadialStudyTimerRing
import com.example.viewmodel.TimerPhase
import com.example.viewmodel.TimerUiState

private val defaultSubjects = listOf("Mathematics", "Science", "English", "History", "Coding")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentFocusScreen(
    family: FamilySpace,
    timerState: TimerUiState,
    milestones: List<Milestone>,
    isOnline: Boolean,
    scheduleEvaluation: ScheduleEvaluation,
    onSelectSubject: (String) -> Unit,
    onConfigureDurations: (studyMin: Int, breakMin: Int) -> Unit,
    onStartStudy: (engageLock: Boolean) -> Unit,
    onPauseResume: () -> Unit,
    onEndEarlyWithPin: () -> Unit,
    onToggleMilestone: (Milestone) -> Unit,
    onAddMilestone: (title: String, subject: String, targetMinutes: Int) -> Unit,
    onOpenCameraTab: () -> Unit,
    onCheckInLocation: () -> Unit
) {
    var engageLockOnStart by remember { mutableStateOf(true) }
    var showAddMilestoneDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            ConnectivityAndSchoolBanner(
                isOnline = isOnline,
                scheduleEvaluation = scheduleEvaluation,
                parentalControlEnabled = family.parentalControlEnabled,
                modifier = Modifier.widthIn(max = 600.dp)
            )
        }

        // Main Study & Break Timer Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Hi, ${family.studentName}",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "School hours: ${scheduleEvaluation.formattedWindow}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onCheckInLocation,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("student_location_checkin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Send safety check-in",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Check In")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        defaultSubjects.forEach { subj ->
                            FilterChip(
                                selected = timerState.subject == subj,
                                onClick = { onSelectSubject(subj) },
                                enabled = timerState.phase == TimerPhase.IDLE || timerState.phase == TimerPhase.COMPLETED,
                                label = { Text(subj) }
                            )
                        }
                    }

                    RadialStudyTimerRing(
                        remainingSeconds = timerState.remainingSeconds,
                        totalSeconds = timerState.totalPhaseSeconds,
                        phase = timerState.phase
                    )

                    if (timerState.phase == TimerPhase.IDLE || timerState.phase == TimerPhase.COMPLETED) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(15 to 5, 25 to 5, 45 to 10).forEach { (study, brk) ->
                                FilterChip(
                                    selected = timerState.plannedStudyMinutes == study && timerState.plannedBreakMinutes == brk,
                                    onClick = { onConfigureDurations(study, brk) },
                                    label = { Text("${study}m / ${brk}m") }
                                )
                            }
                        }

                        if (family.parentalControlEnabled) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Auto-lock",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Engage Full-Screen Study Lock",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    Switch(
                                        checked = engageLockOnStart,
                                        onCheckedChange = { engageLockOnStart = it }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onStartStudy(engageLockOnStart) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("start_study_timer_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Start Study")
                            }
                            OutlinedButton(
                                onClick = onOpenCameraTab,
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("quick_snap_proof_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = "Homework camera")
                                Spacer(Modifier.width(6.dp))
                                Text("Proof")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onPauseResume,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("pause_resume_timer_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(
                                    imageVector = if (timerState.phase == TimerPhase.PAUSED) {
                                        Icons.Filled.PlayArrow
                                    } else {
                                        Icons.Filled.Pause
                                    },
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (timerState.phase == TimerPhase.PAUSED) "Resume" else "Pause")
                            }
                            OutlinedButton(
                                onClick = onEndEarlyWithPin,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("end_timer_early_button"),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("End Session")
                            }
                        }
                    }
                }
            }
        }

        // Daily Learning Milestones Header
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daily Learning Milestones",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(
                    onClick = { showAddMilestoneDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_milestone_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add milestone", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Goal")
                }
            }
        }

        if (milestones.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No daily milestones yet. Add a study goal to track daily progress!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(milestones, key = { it.id }) { milestone ->
                val pct = if (milestone.targetMinutes > 0) {
                    (milestone.completedMinutes.toFloat() / milestone.targetMinutes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Card(
                    onClick = { onToggleMilestone(milestone) },
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .testTag("milestone_card_${milestone.id}"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (milestone.completed) {
                                    Icons.Filled.CheckCircle
                                } else {
                                    Icons.Filled.RadioButtonUnchecked
                                },
                                contentDescription = if (milestone.completed) "Completed" else "Pending",
                                tint = if (milestone.completed) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = milestone.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${milestone.subject} • ${milestone.completedMinutes}/${milestone.targetMinutes} min",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { if (milestone.completed) 1f else pct },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddMilestoneDialog) {
        AddMilestoneDialog(
            onDismiss = { showAddMilestoneDialog = false },
            onSave = { title, subject, minutes ->
                onAddMilestone(title, subject, minutes)
                showAddMilestoneDialog = false
            }
        )
    }
}

@Composable
private fun AddMilestoneDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, subject: String, targetMinutes: Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("Mathematics") }
    var targetMinutes by remember { mutableIntStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Study Milestone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = targetMinutes == mins,
                            onClick = { targetMinutes = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, subject, targetMinutes) },
                enabled = title.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Add Goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
