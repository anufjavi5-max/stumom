package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineLessonEntity
import com.example.data.local.OfflineReportEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LessonsAndReportsScreen(
    lessons: List<OfflineLessonEntity>,
    reports: List<OfflineReportEntity>,
    isOnline: Boolean,
    onToggleLessonCompleted: (OfflineLessonEntity) -> Unit,
    onAddLessonPlan: (subject: String, title: String, summary: String, steps: List<String>, minutes: Int) -> Unit,
    onGenerateReport: (periodLabel: String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Lesson Plans, 1 = Saved Reports
    var showAddLessonDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_offline_lessons")
            ) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Lesson Plans")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_saved_reports")
            ) {
                Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Saved Reports")
            }
        }

        Spacer(Modifier.height(12.dp))

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Offline Lesson Plans", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (isOnline) "Cached locally & synced" else "Offline access ready",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showAddLessonDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_lesson_plan_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Plan")
                        }
                    }
                }

                if (lessons.isEmpty()) {
                    item {
                        EmptyOfflineCard(
                            title = "No Lesson Plans Cached Yet",
                            subtitle = "Create a lesson plan or sync with your family space for offline study anytime."
                        )
                    }
                } else {
                    items(lessons, key = { it.id }) { lesson ->
                        LessonPlanCard(
                            lesson = lesson,
                            onToggleCompleted = { onToggleLessonCompleted(lesson) }
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Saved Activity Reports", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Available offline & exportable",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())
                                onGenerateReport("Activity Summary • $stamp")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("generate_report_button")
                        ) {
                            Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generate")
                        }
                    }
                }

                if (reports.isEmpty()) {
                    item {
                        EmptyOfflineCard(
                            title = "No Saved Reports Yet",
                            subtitle = "Tap Generate to compile study minutes, milestones, and focus insights into an offline-accessible report."
                        )
                    }
                } else {
                    items(reports, key = { it.id }) { report ->
                        SavedReportCard(
                            report = report,
                            onShare = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Stumom Report: ${report.periodLabel}")
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${report.periodLabel}\nStudy: ${report.totalStudyMinutes}m | Sessions: ${report.sessionsCompleted} | Milestones: ${report.milestoneRatePercent}%\n\n${report.summaryText}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Activity Report"))
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showAddLessonDialog) {
        AddLessonPlanDialog(
            onDismiss = { showAddLessonDialog = false },
            onSave = { subject, title, summary, steps, minutes ->
                onAddLessonPlan(subject, title, summary, steps, minutes)
                showAddLessonDialog = false
            }
        )
    }
}

@Composable
private fun LessonPlanCard(
    lesson: OfflineLessonEntity,
    onToggleCompleted: () -> Unit
) {
    Card(
        onClick = onToggleCompleted,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("lesson_card_${lesson.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (lesson.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = if (lesson.completed) "Completed" else "Pending",
                        tint = if (lesson.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(text = lesson.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${lesson.subject} • ${lesson.estimatedMinutes} min",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (lesson.pendingSync) Icons.Filled.Sync else Icons.Filled.DownloadDone,
                            contentDescription = "Offline status",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (lesson.pendingSync) "Queued" else "Offline Ready",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (lesson.summary.isNotBlank()) {
                Text(
                    text = lesson.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            lesson.parsedSteps().forEachIndexed { idx, step ->
                Text(
                    text = "${idx + 1}. $step",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SavedReportCard(
    report: OfflineReportEntity,
    onShare: () -> Unit
) {
    val dateText = remember(report.createdAtMillis) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(report.createdAtMillis))
    }

    Card(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = report.periodLabel, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Saved $dateText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share activity report")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip("${report.totalStudyMinutes}m", "Focus", Modifier.weight(1f))
                StatChip("${report.sessionsCompleted}", "Sessions", Modifier.weight(1f))
                StatChip("${report.milestoneRatePercent}%", "Goals", Modifier.weight(1f))
                StatChip("${report.distractionEvents}", "Alerts", Modifier.weight(1f))
            }

            Text(
                text = report.summaryText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun StatChip(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyOfflineCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddLessonPlanDialog(
    onDismiss: () -> Unit,
    onSave: (subject: String, title: String, summary: String, steps: List<String>, minutes: Int) -> Unit
) {
    var subject by remember { mutableStateOf("Mathematics") }
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var stepsRaw by remember { mutableStateOf("Review notes\nComplete 5 practice problems") }
    var minutes by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Offline Lesson Plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Lesson Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Summary") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stepsRaw,
                    onValueChange = { stepsRaw = it },
                    label = { Text("Steps (one per line)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { if (it.all(Char::isDigit)) minutes = it.take(3) },
                    label = { Text("Estimated Minutes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val steps = stepsRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(subject, title, summary, steps, minutes.toIntOrNull() ?: 25)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
