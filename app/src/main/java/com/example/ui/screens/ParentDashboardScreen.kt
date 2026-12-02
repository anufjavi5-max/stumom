package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.location.LiveLocationManager
import com.example.model.AiStudyRecommendation
import com.example.model.FamilySpace
import com.example.model.Milestone
import com.example.model.ProgressPhoto
import com.example.model.StudySession
import com.example.model.UiState
import com.example.system.ScheduleEvaluation
import com.example.system.UsageDistractionSummary
import com.example.ui.components.ConnectivityAndSchoolBanner
import com.example.ui.components.ParentScheduleAndControlsCard
import com.example.ui.components.SubjectAnalyticsBarChart
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentDashboardScreen(
    family: FamilySpace,
    sessions: List<StudySession>,
    milestones: List<Milestone>,
    photos: List<ProgressPhoto>,
    aiState: UiState<AiStudyRecommendation>,
    usageSummary: UsageDistractionSummary,
    isOnline: Boolean,
    scheduleEvaluation: ScheduleEvaluation,
    onCheckInLocation: () -> Unit,
    onToggleLiveTracking: (Boolean) -> Unit,
    onGenerateAiInsights: () -> Unit,
    onApplyAiCadence: (studyMinutes: Int, breakMinutes: Int) -> Unit,
    onGenerateReport: () -> Unit,
    onSaveSchedule: (Int, Int, Int, Boolean, Int, Int) -> Unit,
    onRequestToggleParentalControl: (Boolean) -> Unit,
    onToggleRemoteStudyLock: (Boolean) -> Unit,
    onUpdateParentPin: (String) -> Unit,
    onRefreshUsageStats: () -> Unit
) {
    val context = LocalContext.current

    val locationPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            onToggleLiveTracking(true)
        }
    }

    val totalStudyMinutes = sessions.sumOf { it.completedMinutes }
    val completedSessionsCount = sessions.count { it.status == "COMPLETED" }
    val totalDistractions = sessions.sumOf { it.distractionCount } + usageSummary.otherAppsOpenedCount
    val milestoneRate = if (milestones.isEmpty()) 0
    else (milestones.count { it.completed } * 100) / milestones.size

    val minutesBySubject = sessions
        .groupBy { it.subject }
        .mapValues { (_, list) -> list.sumOf { it.completedMinutes } }
        .filterValues { it > 0 }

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
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // 1. Multi-Device Family Invite Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${family.familyName} • ${family.memberUids.size} device(s) synced",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Invite Code: ${family.inviteCode}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Join our ${family.familyName} space on Stumom using invite code: ${family.inviteCode}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Family Code"))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share invite code", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite")
                    }
                }
            }
        }

        // 2. Live Location Tracking Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Live Location",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Student Live Location", style = MaterialTheme.typography.titleLarge)
                        }
                        Switch(
                            checked = family.liveTrackingActive,
                            onCheckedChange = { enabled ->
                                if (enabled && !LiveLocationManager.hasLocationPermission(context)) {
                                    val perms = buildList {
                                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }.toTypedArray()
                                    locationPermissionsLauncher.launch(perms)
                                } else {
                                    onToggleLiveTracking(enabled)
                                }
                            },
                            modifier = Modifier.testTag("live_location_switch")
                        )
                    }

                    val locUpdatedLabel = family.locationUpdatedAt?.toDate()?.let {
                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(it)
                    } ?: "No check-in yet"

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = family.lastLocationLabel ?: "Location check-in not sent yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (family.lastLocationLat != null && family.lastLocationLng != null) {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Coords: %.4f, %.4f (±%.0fm) • Updated %s",
                                        family.lastLocationLat,
                                        family.lastLocationLng,
                                        family.lastLocationAccuracy ?: 0.0,
                                        locUpdatedLabel
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = "Tap Check In or enable Live Tracking on the student device.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!LiveLocationManager.hasLocationPermission(context)) {
                                    locationPermissionsLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                } else {
                                    onCheckInLocation()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("parent_refresh_location_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update Check-In")
                        }
                        if (family.lastLocationLat != null && family.lastLocationLng != null) {
                            Button(
                                onClick = {
                                    val geoUri = Uri.parse(
                                        "geo:${family.lastLocationLat},${family.lastLocationLng}?q=${family.lastLocationLat},${family.lastLocationLng}(${Uri.encode(family.studentName)})"
                                    )
                                    context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("View Map")
                            }
                        }
                    }
                }
            }
        }

        // 3. Progress Analytics & Milestones Summary Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Progress Analytics", style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(
                            onClick = onGenerateReport,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("parent_save_report_button")
                        ) {
                            Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Report")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile("${totalStudyMinutes}m", "Study Time", Modifier.weight(1f))
                        MetricTile("$completedSessionsCount", "Sessions", Modifier.weight(1f))
                        MetricTile("$milestoneRate%", "Milestones", Modifier.weight(1f))
                        MetricTile("$totalDistractions", "Alerts", Modifier.weight(1f))
                    }

                    Text("Study Time by Subject", style = MaterialTheme.typography.titleMedium)
                    SubjectAnalyticsBarChart(minutesBySubject = minutesBySubject)

                    Text(
                        text = "${photos.size} homework progress photo(s) • ${milestones.count { it.completed }}/${milestones.size} goals completed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. AI Study Coach Card (Firebase AI Logic - Gemini 3.8 Flash)
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "AI Study Coach",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AI Personalized Study Coach", style = MaterialTheme.typography.titleLarge)
                    }

                    Text(
                        text = "Analyzes academic patterns, subject balance, and focus alerts to tailor study-break blocks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onGenerateAiInsights,
                        enabled = aiState !is UiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_ai_recommendations_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        if (aiState is UiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onSecondary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing Academic Patterns...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Study Recommendations")
                        }
                    }

                    when (aiState) {
                        is UiState.Error -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = aiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is UiState.Success -> {
                            val rec = aiState.data
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = rec.headline,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Suggested Cadence: ${rec.recommendedStudyMinutes} min focus / ${rec.recommendedBreakMinutes} min break",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    if (rec.prioritySubjects.isNotEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            rec.prioritySubjects.forEach { subj ->
                                                AssistChip(onClick = {}, label = { Text(subj) })
                                            }
                                        }
                                    }
                                    rec.studentTips.forEach { tip ->
                                        Text("• $tip", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (rec.parentInsight.isNotBlank()) {
                                        Text(
                                            text = "Parent Note: ${rec.parentInsight}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onApplyAiCadence(rec.recommendedStudyMinutes, rec.recommendedBreakMinutes)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Apply Cadence to Schedule")
                                    }
                                }
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }

        // 5. School Hours & Parental Control Card
        item {
            ParentScheduleAndControlsCard(
                family = family,
                usageSummary = usageSummary,
                onSaveSchedule = onSaveSchedule,
                onRequestToggleParentalControl = onRequestToggleParentalControl,
                onToggleRemoteStudyLock = onToggleRemoteStudyLock,
                onUpdateParentPin = onUpdateParentPin,
                onRefreshUsageStats = onRefreshUsageStats,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun MetricTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
