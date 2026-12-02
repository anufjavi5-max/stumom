package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.model.ActivityReport
import com.example.model.FamilySpace
import com.example.model.LessonPlan
import com.example.model.Milestone
import com.example.model.ProgressPhoto
import com.example.model.SessionStatus
import com.example.model.StudySession
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.system.PinSecurity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> safeSnapshotErrorHandler(
        uid: String,
        path: String
    ): suspend kotlinx.coroutines.flow.FlowCollector<T>.(Throwable) -> Unit = { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeUserFamilies(userId: String): Flow<List<FamilySpace>> = flow {
        val path = "families"
        emitAll(
            db.collection("families")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FamilySpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeFamily(familyId: String, userId: String): Flow<FamilySpace?> = flow {
        val path = "families/$familyId"
        emitAll(
            db.collection("families").document(familyId)
                .snapshots()
                .map { snap ->
                    snap.toObject(FamilySpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeStudySessions(familyId: String, userId: String): Flow<List<StudySession>> = flow {
        val path = "families/$familyId/studySessions"
        emitAll(
            db.collection("families").document(familyId)
                .collection("studySessions")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeMilestones(familyId: String, userId: String): Flow<List<Milestone>> = flow {
        val path = "families/$familyId/milestones"
        emitAll(
            db.collection("families").document(familyId)
                .collection("milestones")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Milestone::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeProgressPhotos(familyId: String, userId: String): Flow<List<ProgressPhoto>> = flow {
        val path = "families/$familyId/progressPhotos"
        emitAll(
            db.collection("families").document(familyId)
                .collection("progressPhotos")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ProgressPhoto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeLessonPlans(familyId: String, userId: String): Flow<List<LessonPlan>> = flow {
        val path = "families/$familyId/lessonPlans"
        emitAll(
            db.collection("families").document(familyId)
                .collection("lessonPlans")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LessonPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    fun observeActivityReports(familyId: String, userId: String): Flow<List<ActivityReport>> = flow {
        val path = "families/$familyId/activityReports"
        emitAll(
            db.collection("families").document(familyId)
                .collection("activityReports")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ActivityReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch(safeSnapshotErrorHandler(userId, path))
        )
    }

    suspend fun ensureUserProfile(role: UserRole = UserRole.STUDENT): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val existing = docRef.get().await()
            val cleanName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Stumom Member").take(80)
            val cleanEmail = (user.email ?: "").take(120)
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "preferredRole" to role.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "email" to cleanEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredRole(role: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredRole" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createFamilySpace(
        familyName: String,
        studentName: String,
        parentPin: String,
        initialRole: UserRole
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanFamily = familyName.trim().take(80)
        val cleanStudent = studentName.trim().take(80)
        if (cleanFamily.isEmpty() || cleanStudent.isEmpty() || parentPin.trim().length < 4) {
            return Result.failure(IllegalArgumentException("Enter family name, student name, and a 4+ digit PIN."))
        }

        val familyId = "fam_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val inviteCode = generateInviteCode()
        val pinHash = PinSecurity.hashPin(parentPin)
        val path = "families/$familyId"

        return try {
            ensureUserProfile(initialRole)

            val familyPayload = mapOf(
                "familyName" to cleanFamily,
                "studentName" to cleanStudent,
                "inviteCode" to inviteCode,
                "ownerUid" to uid,
                "memberUids" to listOf(uid),
                "parentPinHash" to pinHash,
                "parentalControlEnabled" to true,
                "studyLockActive" to false,
                "schoolStartMinutes" to 480,
                "schoolEndMinutes" to 900,
                "schoolDaysMask" to 31,
                "autoLockDuringSchool" to true,
                "defaultStudyMinutes" to 25,
                "defaultBreakMinutes" to 5,
                "liveTrackingActive" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("families").document(familyId).set(familyPayload).await()

            val invitePayload = mapOf(
                "inviteCode" to inviteCode,
                "familyId" to familyId,
                "familyName" to cleanFamily,
                "ownerUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("familyInvites").document(inviteCode).set(invitePayload).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "preferredRole" to initialRole.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            seedStarterLearningPlan(familyId, uid)
            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun seedStarterLearningPlan(familyId: String, uid: String) {
        val famRef = db.collection("families").document(familyId)
        val starterLessons = listOf(
            Triple(
                "Mathematics",
                "Core Problem Solving Practice",
                listOf(
                    "Review yesterday's worked examples for 5 minutes",
                    "Solve 6 practice exercises without calculator",
                    "Snap a homework check-in photo when finished"
                )
            ),
            Triple(
                "Science",
                "Concept Map & Reading Digest",
                listOf(
                    "Read assigned chapter summary",
                    "Write 3 key takeaways in your notebook",
                    "Draw one labeled concept diagram"
                )
            )
        )
        starterLessons.forEach { (subject, title, steps) ->
            famRef.collection("lessonPlans").document().set(
                mapOf(
                    "familyId" to familyId,
                    "userId" to uid,
                    "memberUids" to listOf(uid),
                    "subject" to subject,
                    "title" to title,
                    "summary" to "Offline-ready study guide for focused daily practice.",
                    "steps" to steps,
                    "estimatedMinutes" to 25,
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        famRef.collection("milestones").document().set(
            mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberUids" to listOf(uid),
                "title" to "Complete 1 Focused Study Block",
                "subject" to "Mathematics",
                "targetMinutes" to 25,
                "completedMinutes" to 0,
                "completed" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun joinFamilyByInviteCode(
        rawCode: String,
        role: UserRole
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length < 6 || code.length > 12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character family invite code."))
        }
        return try {
            ensureUserProfile(role)
            val inviteSnap = db.collection("familyInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Family invite code '$code' was not found."))
            }
            val familyId = inviteSnap.getString("familyId")
                ?: return Result.failure(IllegalStateException("Invite is missing family reference."))

            val famRef = db.collection("families").document(familyId)
            famRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Backfill memberUids on existing subcollection docs so the new member can observe them
            val subCollections = listOf(
                "studySessions", "milestones", "progressPhotos", "lessonPlans", "activityReports"
            )
            subCollections.forEach { sub ->
                val docs = famRef.collection(sub).get().await()
                docs.documents.forEach { doc ->
                    doc.reference.update(
                        mapOf(
                            "memberUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "preferredRole" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "familyInvites/$code")
            Result.failure(e)
        }
    }

    suspend fun updateFamilyControls(
        familyId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("families").document(familyId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLocation(
        familyId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        placeLabel: String,
        liveTrackingActive: Boolean
    ): Result<Unit> {
        return updateFamilyControls(
            familyId = familyId,
            updates = mapOf(
                "lastLocationLat" to latitude.coerceIn(-90.0, 90.0),
                "lastLocationLng" to longitude.coerceIn(-180.0, 180.0),
                "lastLocationAccuracy" to accuracyMeters.coerceIn(0.0, 50000.0),
                "lastLocationLabel" to placeLabel.take(120),
                "liveTrackingActive" to liveTrackingActive,
                "locationUpdatedAt" to FieldValue.serverTimestamp()
            )
        )
    }

    suspend fun createStudySession(
        familyId: String,
        memberUids: List<String>,
        subject: String,
        plannedMinutes: Int,
        breakMinutes: Int,
        lockTriggered: Boolean
    ): Result<String> {
        val path = "families/$familyId/studySessions"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("families").document(familyId)
                .collection("studySessions").document()
            val payload = mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberUids" to (memberUids + uid).distinct().take(10),
                "subject" to subject.trim().ifBlank { "General Study" }.take(60),
                "plannedMinutes" to plannedMinutes.coerceIn(1, 180),
                "completedMinutes" to 0,
                "breakMinutes" to breakMinutes.coerceIn(0, 60),
                "status" to SessionStatus.ACTIVE.name,
                "distractionCount" to 0,
                "lockTriggered" to lockTriggered,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudySession(
        familyId: String,
        sessionId: String,
        completedMinutes: Int,
        status: SessionStatus,
        distractionCount: Int
    ): Result<Unit> {
        val path = "families/$familyId/studySessions/$sessionId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("studySessions").document(sessionId)
                .update(
                    mapOf(
                        "completedMinutes" to completedMinutes.coerceIn(0, 180),
                        "status" to status.name,
                        "distractionCount" to distractionCount.coerceIn(0, 500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMilestone(
        familyId: String,
        memberUids: List<String>,
        title: String,
        subject: String,
        targetMinutes: Int
    ): Result<Unit> {
        val path = "families/$familyId/milestones"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Milestone title cannot be blank." }
            db.collection("families").document(familyId)
                .collection("milestones").document()
                .set(
                    mapOf(
                        "familyId" to familyId,
                        "userId" to uid,
                        "memberUids" to (memberUids + uid).distinct().take(10),
                        "title" to cleanTitle,
                        "subject" to subject.trim().ifBlank { "General" }.take(60),
                        "targetMinutes" to targetMinutes.coerceIn(5, 600),
                        "completedMinutes" to 0,
                        "completed" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMilestoneProgress(
        familyId: String,
        milestoneId: String,
        completedMinutes: Int,
        completed: Boolean
    ): Result<Unit> {
        val path = "families/$familyId/milestones/$milestoneId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("milestones").document(milestoneId)
                .update(
                    mapOf(
                        "completedMinutes" to completedMinutes.coerceIn(0, 600),
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addProgressPhoto(
        familyId: String,
        memberUids: List<String>,
        subject: String,
        caption: String,
        thumbnailBase64: String,
        localFilePath: String?
    ): Result<Unit> {
        val path = "families/$familyId/progressPhotos"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "familyId" to familyId,
                "userId" to uid,
                "memberUids" to (memberUids + uid).distinct().take(10),
                "subject" to subject.trim().ifBlank { "Homework" }.take(60),
                "caption" to caption.trim().take(240),
                "thumbnailBase64" to thumbnailBase64.take(450000),
                "localFilePath" to localFilePath?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("families").document(familyId)
                .collection("progressPhotos").document()
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveLessonPlan(
        familyId: String,
        lessonId: String,
        memberUids: List<String>,
        subject: String,
        title: String,
        summary: String,
        steps: List<String>,
        estimatedMinutes: Int,
        completed: Boolean
    ): Result<Unit> {
        val path = "families/$familyId/lessonPlans/$lessonId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("families").document(familyId)
                .collection("lessonPlans").document(lessonId)
            val snap = docRef.get().await()
            val cleanTitle = title.trim().ifBlank { "Study Plan" }.take(120)
            val cleanSteps = steps.map { it.trim().take(180) }.filter { it.isNotEmpty() }.take(20)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "familyId" to familyId,
                        "userId" to uid,
                        "memberUids" to (memberUids + uid).distinct().take(10),
                        "subject" to subject.trim().ifBlank { "General" }.take(60),
                        "title" to cleanTitle,
                        "summary" to summary.trim().take(500),
                        "steps" to cleanSteps,
                        "estimatedMinutes" to estimatedMinutes.coerceIn(5, 240),
                        "completed" to completed,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "subject" to subject.trim().ifBlank { "General" }.take(60),
                        "title" to cleanTitle,
                        "summary" to summary.trim().take(500),
                        "steps" to cleanSteps,
                        "estimatedMinutes" to estimatedMinutes.coerceIn(5, 240),
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveActivityReport(
        familyId: String,
        reportId: String,
        memberUids: List<String>,
        periodLabel: String,
        totalStudyMinutes: Int,
        sessionsCompleted: Int,
        distractionEvents: Int,
        milestoneRatePercent: Int,
        summaryText: String
    ): Result<Unit> {
        val path = "families/$familyId/activityReports/$reportId"
        return try {
            val uid = requireUserId()
            db.collection("families").document(familyId)
                .collection("activityReports").document(reportId)
                .set(
                    mapOf(
                        "familyId" to familyId,
                        "userId" to uid,
                        "memberUids" to (memberUids + uid).distinct().take(10),
                        "periodLabel" to periodLabel.trim().take(80),
                        "totalStudyMinutes" to totalStudyMinutes.coerceIn(0, 100000),
                        "sessionsCompleted" to sessionsCompleted.coerceIn(0, 5000),
                        "distractionEvents" to distractionEvents.coerceIn(0, 5000),
                        "milestoneRatePercent" to milestoneRatePercent.coerceIn(0, 100),
                        "summaryText" to summaryText.trim().take(4000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }
}
