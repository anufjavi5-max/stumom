package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StumomDao {
    @Query("SELECT * FROM offline_lessons WHERE familyId = :familyId ORDER BY updatedAtMillis DESC")
    fun observeLessons(familyId: String): Flow<List<OfflineLessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLesson(lesson: OfflineLessonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLessons(lessons: List<OfflineLessonEntity>)

    @Query("SELECT * FROM offline_lessons WHERE familyId = :familyId AND pendingSync = 1")
    suspend fun getPendingLessons(familyId: String): List<OfflineLessonEntity>

    @Query("DELETE FROM offline_lessons WHERE id = :lessonId")
    suspend fun deleteLesson(lessonId: String)

    @Query("SELECT * FROM offline_reports WHERE familyId = :familyId ORDER BY createdAtMillis DESC")
    fun observeReports(familyId: String): Flow<List<OfflineReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: OfflineReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReports(reports: List<OfflineReportEntity>)

    @Query("SELECT * FROM offline_reports WHERE familyId = :familyId AND pendingSync = 1")
    suspend fun getPendingReports(familyId: String): List<OfflineReportEntity>

    @Query("SELECT * FROM pending_study_logs WHERE familyId = :familyId ORDER BY createdAtMillis ASC")
    suspend fun getPendingStudyLogs(familyId: String): List<PendingStudyLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingStudyLog(log: PendingStudyLogEntity)

    @Query("DELETE FROM pending_study_logs WHERE id = :logId")
    suspend fun deletePendingStudyLog(logId: String)
}
