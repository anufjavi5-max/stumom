package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    STUDENT,
    PARENT;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: STUDENT
    }
}

enum class SessionStatus {
    ACTIVE,
    BREAK,
    COMPLETED,
    INTERRUPTED;

    companion object {
        fun fromRaw(raw: String?): SessionStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeFamilyId: String? = null,
    val preferredRole: String = UserRole.STUDENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyInvite(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val ownerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilySpace(
    @DocumentId val id: String = "",
    val familyName: String = "",
    val studentName: String = "",
    val inviteCode: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val parentPinHash: String = "",
    val parentalControlEnabled: Boolean = true,
    val studyLockActive: Boolean = false,
    val schoolStartMinutes: Int = 480,
    val schoolEndMinutes: Int = 900,
    val schoolDaysMask: Int = 31, // Mon-Fri bits 0..4
    val autoLockDuringSchool: Boolean = true,
    val defaultStudyMinutes: Int = 25,
    val defaultBreakMinutes: Int = 5,
    val lastLocationLat: Double? = null,
    val lastLocationLng: Double? = null,
    val lastLocationAccuracy: Double? = null,
    val lastLocationLabel: String? = null,
    val liveTrackingActive: Boolean = false,
    val locationUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val subject: String = "Mathematics",
    val plannedMinutes: Int = 25,
    val completedMinutes: Int = 0,
    val breakMinutes: Int = 5,
    val status: String = SessionStatus.ACTIVE.name,
    val distractionCount: Int = 0,
    val lockTriggered: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Milestone(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val subject: String = "Mathematics",
    val targetMinutes: Int = 30,
    val completedMinutes: Int = 0,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProgressPhoto(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val subject: String = "Mathematics",
    val caption: String = "",
    val thumbnailBase64: String = "",
    val localFilePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LessonPlan(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val subject: String = "Mathematics",
    val title: String = "",
    val summary: String = "",
    val steps: List<String> = emptyList(),
    val estimatedMinutes: Int = 25,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityReport(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val periodLabel: String = "",
    val totalStudyMinutes: Int = 0,
    val sessionsCompleted: Int = 0,
    val distractionEvents: Int = 0,
    val milestoneRatePercent: Int = 0,
    val summaryText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AiStudyRecommendation(
    val headline: String,
    val recommendedStudyMinutes: Int,
    val recommendedBreakMinutes: Int,
    val prioritySubjects: List<String>,
    val studentTips: List<String>,
    val parentInsight: String
)
