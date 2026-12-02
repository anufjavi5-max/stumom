package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.local.OfflineLessonEntity
import com.example.data.local.OfflineReportEntity
import com.example.data.local.PendingStudyLogEntity
import com.example.data.local.StumomDao
import com.example.model.ActivityReport
import com.example.model.LessonPlan
import com.example.model.SessionStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.UUID

class OfflineRepository(
    private val context: Context,
    private val dao: StumomDao,
    private val familyRepository: FamilyRepository
) {
    fun observeConnectivity(): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(true)
            close()
            return@callbackFlow
        }

        fun checkOnline(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        trySend(checkOnline())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(checkOnline())
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    fun observeOfflineLessons(familyId: String): Flow<List<OfflineLessonEntity>> =
        dao.observeLessons(familyId)

    fun observeOfflineReports(familyId: String): Flow<List<OfflineReportEntity>> =
        dao.observeReports(familyId)

    suspend fun cacheRemoteLessons(familyId: String, lessons: List<LessonPlan>) {
        if (lessons.isEmpty()) return
        val entities = lessons.map { lesson ->
            OfflineLessonEntity(
                id = lesson.id,
                familyId = familyId,
                subject = lesson.subject,
                title = lesson.title,
                summary = lesson.summary,
                stepsJson = OfflineLessonEntity.encodeSteps(lesson.steps),
                estimatedMinutes = lesson.estimatedMinutes,
                completed = lesson.completed,
                downloadedOffline = true,
                pendingSync = false,
                updatedAtMillis = lesson.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            )
        }
        dao.upsertLessons(entities)
    }

    suspend fun cacheRemoteReports(familyId: String, reports: List<ActivityReport>) {
        if (reports.isEmpty()) return
        val entities = reports.map { report ->
            OfflineReportEntity(
                id = report.id,
                familyId = familyId,
                periodLabel = report.periodLabel,
                totalStudyMinutes = report.totalStudyMinutes,
                sessionsCompleted = report.sessionsCompleted,
                distractionEvents = report.distractionEvents,
                milestoneRatePercent = report.milestoneRatePercent,
                summaryText = report.summaryText,
                pendingSync = false,
                createdAtMillis = report.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            )
        }
        dao.upsertReports(entities)
    }

    suspend fun saveLessonOfflineFirst(
        familyId: String,
        memberUids: List<String>,
        lessonId: String = "lesson_${UUID.randomUUID().toString().replace("-", "").take(12)}",
        subject: String,
        title: String,
        summary: String,
        steps: List<String>,
        estimatedMinutes: Int,
        completed: Boolean
    ): Result<Unit> {
        val entity = OfflineLessonEntity(
            id = lessonId,
            familyId = familyId,
            subject = subject,
            title = title,
            summary = summary,
            stepsJson = OfflineLessonEntity.encodeSteps(steps),
            estimatedMinutes = estimatedMinutes,
            completed = completed,
            downloadedOffline = true,
            pendingSync = true,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertLesson(entity)

        val remoteResult = familyRepository.saveLessonPlan(
            familyId = familyId,
            lessonId = lessonId,
            memberUids = memberUids,
            subject = subject,
            title = title,
            summary = summary,
            steps = steps,
            estimatedMinutes = estimatedMinutes,
            completed = completed
        )
        if (remoteResult.isSuccess) {
            dao.upsertLesson(entity.copy(pendingSync = false))
        }
        return Result.success(Unit)
    }

    suspend fun saveReportOfflineFirst(
        familyId: String,
        memberUids: List<String>,
        periodLabel: String,
        totalStudyMinutes: Int,
        sessionsCompleted: Int,
        distractionEvents: Int,
        milestoneRatePercent: Int,
        summaryText: String
    ): Result<Unit> {
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = OfflineReportEntity(
            id = reportId,
            familyId = familyId,
            periodLabel = periodLabel,
            totalStudyMinutes = totalStudyMinutes,
            sessionsCompleted = sessionsCompleted,
            distractionEvents = distractionEvents,
            milestoneRatePercent = milestoneRatePercent,
            summaryText = summaryText,
            pendingSync = true,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertReport(entity)

        val remoteResult = familyRepository.saveActivityReport(
            familyId = familyId,
            reportId = reportId,
            memberUids = memberUids,
            periodLabel = periodLabel,
            totalStudyMinutes = totalStudyMinutes,
            sessionsCompleted = sessionsCompleted,
            distractionEvents = distractionEvents,
            milestoneRatePercent = milestoneRatePercent,
            summaryText = summaryText
        )
        if (remoteResult.isSuccess) {
            dao.upsertReport(entity.copy(pendingSync = false))
        }
        return Result.success(Unit)
    }

    suspend fun queuePendingStudyLog(
        familyId: String,
        subject: String,
        plannedMinutes: Int,
        completedMinutes: Int,
        breakMinutes: Int,
        status: SessionStatus,
        distractionCount: Int,
        lockTriggered: Boolean
    ) {
        dao.insertPendingStudyLog(
            PendingStudyLogEntity(
                id = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                familyId = familyId,
                subject = subject,
                plannedMinutes = plannedMinutes,
                completedMinutes = completedMinutes,
                breakMinutes = breakMinutes,
                status = status.name,
                distractionCount = distractionCount,
                lockTriggered = lockTriggered
            )
        )
    }

    suspend fun flushPendingSync(familyId: String, memberUids: List<String>) {
        dao.getPendingLessons(familyId).forEach { lesson ->
            val res = familyRepository.saveLessonPlan(
                familyId = familyId,
                lessonId = lesson.id,
                memberUids = memberUids,
                subject = lesson.subject,
                title = lesson.title,
                summary = lesson.summary,
                steps = lesson.parsedSteps(),
                estimatedMinutes = lesson.estimatedMinutes,
                completed = lesson.completed
            )
            if (res.isSuccess) {
                dao.upsertLesson(lesson.copy(pendingSync = false))
            }
        }

        dao.getPendingReports(familyId).forEach { report ->
            val res = familyRepository.saveActivityReport(
                familyId = familyId,
                reportId = report.id,
                memberUids = memberUids,
                periodLabel = report.periodLabel,
                totalStudyMinutes = report.totalStudyMinutes,
                sessionsCompleted = report.sessionsCompleted,
                distractionEvents = report.distractionEvents,
                milestoneRatePercent = report.milestoneRatePercent,
                summaryText = report.summaryText
            )
            if (res.isSuccess) {
                dao.upsertReport(report.copy(pendingSync = false))
            }
        }

        dao.getPendingStudyLogs(familyId).forEach { log ->
            val created = familyRepository.createStudySession(
                familyId = familyId,
                memberUids = memberUids,
                subject = log.subject,
                plannedMinutes = log.plannedMinutes,
                breakMinutes = log.breakMinutes,
                lockTriggered = log.lockTriggered
            )
            created.onSuccess { sessionId ->
                familyRepository.updateStudySession(
                    familyId = familyId,
                    sessionId = sessionId,
                    completedMinutes = log.completedMinutes,
                    status = SessionStatus.fromRaw(log.status),
                    distractionCount = log.distractionCount
                ).onSuccess {
                    dao.deletePendingStudyLog(log.id)
                }
            }
        }
    }
}
