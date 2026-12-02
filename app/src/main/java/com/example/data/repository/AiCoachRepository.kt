package com.example.data.repository

import android.util.Log
import com.example.model.AiStudyRecommendation
import com.example.model.Milestone
import com.example.model.StudySession
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiCoachRepository"

class AiCoachRepository {
    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Short encouraging headline summarizing study rhythm"),
            "recommendedStudyMinutes" to Schema.integer(description = "Recommended single study block duration between 15 and 60 minutes"),
            "recommendedBreakMinutes" to Schema.integer(description = "Recommended break duration between 5 and 20 minutes"),
            "prioritySubjects" to Schema.array(
                items = Schema.string(),
                description = "Top 2-3 subjects to focus on next"
            ),
            "studentTips" to Schema.array(
                items = Schema.string(),
                description = "3 concise actionable study tips tailored to observed patterns"
            ),
            "parentInsight" to Schema.string(description = "Practical 2-sentence guidance for parents supporting this student")
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recommendationSchema
            }
        )
    }

    suspend fun generateStudyRecommendations(
        studentName: String,
        sessions: List<StudySession>,
        milestones: List<Milestone>,
        schoolWindowLabel: String,
        recentAppSwitches: Int
    ): Result<AiStudyRecommendation> {
        val totalMinutes = sessions.sumOf { it.completedMinutes }
        val completedSessions = sessions.count { it.status == "COMPLETED" }
        val totalDistractions = sessions.sumOf { it.distractionCount } + recentAppSwitches
        val bySubject = sessions.groupBy { it.subject }
            .mapValues { (_, list) -> list.sumOf { it.completedMinutes } }
            .entries.joinToString(", ") { "${it.key}: ${it.value}m" }
            .ifBlank { "No sessions logged yet" }

        val completedMilestones = milestones.count { it.completed }
        val pendingMilestones = milestones.filter { !it.completed }.joinToString(", ") { "${it.title} (${it.subject})" }
            .ifBlank { "None" }

        val prompt = """
            You are an academic study coach for school student $studentName in the Stumom family app.
            Analyze these observed academic patterns and generate personalized study recommendations:
            - School hours schedule: $schoolWindowLabel
            - Total logged study minutes: $totalMinutes across $completedSessions completed sessions
            - Subject breakdown: $bySubject
            - Distraction / app-switch events: $totalDistractions
            - Milestones completed: $completedMilestones of ${milestones.size}
            - Pending milestones: $pendingMilestones
            Keep recommendations warm, encouraging, realistic for a school student, and actionable.
        """.trimIndent()

        return try {
            val response = withTimeout(60_000L) {
                model.generateContent(prompt)
            }
            val jsonText = response.text
                ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))

            val json = JSONObject(jsonText)
            val subjectsArray = json.optJSONArray("prioritySubjects")
            val prioritySubjects = if (subjectsArray != null) {
                (0 until subjectsArray.length()).map { subjectsArray.getString(it) }
            } else emptyList()

            val tipsArray = json.optJSONArray("studentTips")
            val studentTips = if (tipsArray != null) {
                (0 until tipsArray.length()).map { tipsArray.getString(it) }
            } else emptyList()

            Result.success(
                AiStudyRecommendation(
                    headline = json.optString("headline", "Balanced Focus Rhythm"),
                    recommendedStudyMinutes = json.optInt("recommendedStudyMinutes", 25).coerceIn(10, 90),
                    recommendedBreakMinutes = json.optInt("recommendedBreakMinutes", 5).coerceIn(3, 30),
                    prioritySubjects = prioritySubjects,
                    studentTips = studentTips,
                    parentInsight = json.optString("parentInsight", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Coach recommendation timed out", e)
            Result.failure(IllegalStateException("AI study coach timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            Result.failure(e)
        }
    }
}
