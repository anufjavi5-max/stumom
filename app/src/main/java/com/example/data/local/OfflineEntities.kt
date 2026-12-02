package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray

@Entity(tableName = "offline_lessons")
data class OfflineLessonEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val subject: String,
    val title: String,
    val summary: String,
    val stepsJson: String,
    val estimatedMinutes: Int,
    val completed: Boolean,
    val downloadedOffline: Boolean = true,
    val pendingSync: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun parsedSteps(): List<String> {
        return try {
            val array = JSONArray(stepsJson)
            (0 until array.length()).map { array.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun encodeSteps(steps: List<String>): String = JSONArray(steps).toString()
    }
}

@Entity(tableName = "offline_reports")
data class OfflineReportEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val periodLabel: String,
    val totalStudyMinutes: Int,
    val sessionsCompleted: Int,
    val distractionEvents: Int,
    val milestoneRatePercent: Int,
    val summaryText: String,
    val pendingSync: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_study_logs")
data class PendingStudyLogEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val subject: String,
    val plannedMinutes: Int,
    val completedMinutes: Int,
    val breakMinutes: Int,
    val status: String,
    val distractionCount: Int,
    val lockTriggered: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis()
)
