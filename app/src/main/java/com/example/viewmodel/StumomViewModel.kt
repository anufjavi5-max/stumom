package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.OfflineLessonEntity
import com.example.data.local.OfflineReportEntity
import com.example.data.local.PreferencesStore
import com.example.data.repository.AiCoachRepository
import com.example.data.repository.FamilyRepository
import com.example.data.repository.OfflineRepository
import com.example.location.LiveLocationManager
import com.example.location.LiveLocationService
import com.example.model.AiStudyRecommendation
import com.example.model.FamilySpace
import com.example.model.LessonPlan
import com.example.model.Milestone
import com.example.model.ProgressPhoto
import com.example.model.StudySession
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.system.PinSecurity
import com.example.system.SchoolScheduleEvaluator
import com.example.system.UsageDistractionSummary
import com.example.system.UsageStatsHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class StumomViewModel(
    private val familyRepository: FamilyRepository,
    private val offlineRepository: OfflineRepository,
    private val aiCoachRepository: AiCoachRepository,
    private val preferencesStore: PreferencesStore,
    private val currentUserId: String
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = offlineRepository.observeConnectivity()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val localPrefs = preferencesStore.prefsFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            com.example.data.local.LocalPrefsState()
        )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _aiState = MutableStateFlow<UiState<AiStudyRecommendation>>(UiState.Idle)
    val aiState: StateFlow<UiState<AiStudyRecommendation>> = _aiState.asStateFlow()

    private val _usageSummary = MutableStateFlow(
        UsageDistractionSummary(hasPermission = false, otherAppsOpenedCount = 0, recentPackageNames = emptyList())
    )
    val usageSummary: StateFlow<UsageDistractionSummary> = _usageSummary.asStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> = familyRepository.observeUserProfile(currentUserId)
        .asUiState("Failed to load user profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val familiesState: StateFlow<UiState<List<FamilySpace>>> = familyRepository.observeUserFamilies(currentUserId)
        .asUiState("Failed to load family spaces")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeFamilyState: StateFlow<UiState<FamilySpace?>> = combine(
        userProfileState,
        familiesState
    ) { profileUi, famListUi ->
        when {
            famListUi is UiState.Error -> UiState.Error(famListUi.message)
            profileUi is UiState.Error -> UiState.Error(profileUi.message)
            famListUi is UiState.Loading -> UiState.Loading
            famListUi is UiState.Success -> {
                val list = famListUi.data
                val preferredId = (profileUi as? UiState.Success)?.data?.activeFamilyId
                val matched = list.firstOrNull { it.id == preferredId } ?: list.firstOrNull()
                UiState.Success(matched)
            }
            else -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val activeFamilyIdFlow: Flow<String?> = activeFamilyState.map { state ->
        (state as? UiState.Success)?.data?.id
    }

    val studySessions: StateFlow<List<StudySession>> = activeFamilyIdFlow
        .flatMapLatest { famId ->
            if (famId.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeStudySessions(famId, currentUserId)
                .catch { error ->
                    unwrapFirestoreOrThrow(error, "studySessions")
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val milestones: StateFlow<List<Milestone>> = activeFamilyIdFlow
        .flatMapLatest { famId ->
            if (famId.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeMilestones(famId, currentUserId)
                .catch { error ->
                    unwrapFirestoreOrThrow(error, "milestones")
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val progressPhotos: StateFlow<List<ProgressPhoto>> = activeFamilyIdFlow
        .flatMapLatest { famId ->
            if (famId.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeProgressPhotos(famId, currentUserId)
                .catch { error ->
                    unwrapFirestoreOrThrow(error, "progressPhotos")
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val offlineLessons: StateFlow<List<OfflineLessonEntity>> = activeFamilyIdFlow
        .flatMapLatest { famId ->
            if (famId.isNullOrBlank()) flowOf(emptyList())
            else offlineRepository.observeOfflineLessons(famId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val offlineReports: StateFlow<List<OfflineReportEntity>> = activeFamilyIdFlow
        .flatMapLatest { famId ->
            if (famId.isNullOrBlank()) flowOf(emptyList())
            else offlineRepository.observeOfflineReports(famId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            familyRepository.ensureUserProfile()
        }

        // Sync remote family PIN hash locally for offline Parent PIN unlock
        viewModelScope.launch {
            activeFamilyState.collect { state ->
                val fam = (state as? UiState.Success)?.data ?: return@collect
                if (fam.parentPinHash.isNotBlank()) {
                    preferencesStore.setCachedPinHash(fam.parentPinHash)
                }
            }
        }

        // Cache remote lesson plans into Room for guaranteed offline access
        viewModelScope.launch {
            activeFamilyIdFlow.flatMapLatest { famId ->
                if (famId.isNullOrBlank()) flowOf(emptyList<LessonPlan>())
                else familyRepository.observeLessonPlans(famId, currentUserId)
                    .catch { error ->
                        unwrapFirestoreOrThrow(error, "lessonPlans")
                        emit(emptyList())
                    }
            }.collect { lessons ->
                val famId = (activeFamilyState.value as? UiState.Success)?.data?.id ?: return@collect
                offlineRepository.cacheRemoteLessons(famId, lessons)
            }
        }

        // Cache remote activity reports into Room for guaranteed offline access
        viewModelScope.launch {
            activeFamilyIdFlow.flatMapLatest { famId ->
                if (famId.isNullOrBlank()) flowOf(emptyList())
                else familyRepository.observeActivityReports(famId, currentUserId)
                    .catch { error ->
                        unwrapFirestoreOrThrow(error, "activityReports")
                        emit(emptyList())
                    }
            }.collect { reports ->
                val famId = (activeFamilyState.value as? UiState.Success)?.data?.id ?: return@collect
                offlineRepository.cacheRemoteReports(famId, reports)
            }
        }

        // Flush pending offline updates whenever connectivity returns
        viewModelScope.launch {
            combine(isOnline, activeFamilyState) { online, famState ->
                online to (famState as? UiState.Success)?.data
            }.collect { (online, fam) ->
                if (online && fam != null) {
                    offlineRepository.flushPendingSync(fam.id, fam.memberUids)
                }
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun refreshUsageStats(context: Context) {
        _usageSummary.value = UsageStatsHelper.queryRecentDistractions(context)
    }

    fun createFamilySpace(
        familyName: String,
        studentName: String,
        parentPin: String,
        initialRole: UserRole
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = familyRepository.createFamilySpace(familyName, studentName, parentPin, initialRole)
            _isBusy.value = false
            result.onSuccess {
                preferencesStore.setActiveRole(initialRole)
                preferencesStore.setCachedPinHash(PinSecurity.hashPin(parentPin))
                _actionMessage.value = "Family space created! Share your invite code with family devices."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Failed to create family space."
            }
        }
    }

    fun joinFamilyByCode(inviteCode: String, role: UserRole) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = familyRepository.joinFamilyByInviteCode(inviteCode, role)
            _isBusy.value = false
            result.onSuccess {
                preferencesStore.setActiveRole(role)
                _actionMessage.value = "Joined family space successfully."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Could not join family space."
            }
        }
    }

    fun verifyParentPin(rawPin: String): Boolean {
        val famHash = (activeFamilyState.value as? UiState.Success)?.data?.parentPinHash
        val expectedHash = famHash?.takeIf { it.isNotBlank() } ?: localPrefs.value.cachedPinHash
        return PinSecurity.verifyPin(rawPin, expectedHash)
    }

    fun switchRole(targetRole: UserRole) {
        viewModelScope.launch {
            preferencesStore.setActiveRole(targetRole)
            familyRepository.updatePreferredRole(targetRole)
        }
    }

    fun setDarkModeOverride(dark: Boolean?) {
        viewModelScope.launch {
            preferencesStore.setDarkModeOverride(dark)
        }
    }

    fun updateSchoolSchedule(
        startMinutes: Int,
        endMinutes: Int,
        daysMask: Int,
        autoLockDuringSchool: Boolean,
        defaultStudyMinutes: Int,
        defaultBreakMinutes: Int
    ) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.updateFamilyControls(
                fam.id,
                mapOf(
                    "schoolStartMinutes" to startMinutes.coerceIn(0, 1439),
                    "schoolEndMinutes" to endMinutes.coerceIn(0, 1439),
                    "schoolDaysMask" to daysMask.coerceIn(0, 127),
                    "autoLockDuringSchool" to autoLockDuringSchool,
                    "defaultStudyMinutes" to defaultStudyMinutes.coerceIn(5, 180),
                    "defaultBreakMinutes" to defaultBreakMinutes.coerceIn(1, 60)
                )
            )
            _isBusy.value = false
            _actionMessage.value = if (res.isSuccess) "School schedule & study hours saved." else "Failed to save schedule."
        }
    }

    fun setParentalControlEnabled(enabled: Boolean) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val updates = mutableMapOf<String, Any>("parentalControlEnabled" to enabled)
            if (!enabled) {
                updates["studyLockActive"] = false
                preferencesStore.setLocalStudyLock(false)
            }
            val res = familyRepository.updateFamilyControls(fam.id, updates)
            _actionMessage.value = if (res.isSuccess) {
                if (enabled) "Parental Control Mode enabled." else "Parental Control Mode turned off."
            } else {
                "Failed to update parental control mode."
            }
        }
    }

    fun setRemoteStudyLock(active: Boolean) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            preferencesStore.setLocalStudyLock(active)
            familyRepository.updateFamilyControls(fam.id, mapOf("studyLockActive" to active))
        }
    }

    fun updateParentPin(newPin: String) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        if (newPin.trim().length < 4) {
            _actionMessage.value = "PIN must be at least 4 digits."
            return
        }
        val hash = PinSecurity.hashPin(newPin)
        viewModelScope.launch {
            preferencesStore.setCachedPinHash(hash)
            val res = familyRepository.updateFamilyControls(fam.id, mapOf("parentPinHash" to hash))
            _actionMessage.value = if (res.isSuccess) "Parent PIN updated." else "Failed to update Parent PIN."
        }
    }

    fun triggerLocationCheckIn(context: Context) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val locResult = LiveLocationManager.fetchCurrentLocation(context)
            locResult.onSuccess { checkIn ->
                familyRepository.updateLocation(
                    familyId = fam.id,
                    latitude = checkIn.latitude,
                    longitude = checkIn.longitude,
                    accuracyMeters = checkIn.accuracyMeters,
                    placeLabel = checkIn.placeLabel,
                    liveTrackingActive = fam.liveTrackingActive
                )
                _actionMessage.value = "Location updated: ${checkIn.placeLabel}"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not fetch GPS location."
            }
            _isBusy.value = false
        }
    }

    fun setLiveTracking(context: Context, active: Boolean) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            if (active) {
                LiveLocationService.start(context, fam.id)
                triggerLocationCheckIn(context)
            } else {
                LiveLocationService.stop(context)
            }
            familyRepository.updateFamilyControls(fam.id, mapOf("liveTrackingActive" to active))
        }
    }

    fun addMilestone(title: String, subject: String, targetMinutes: Int) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = familyRepository.addMilestone(fam.id, fam.memberUids, title, subject, targetMinutes)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add milestone."
            }
        }
    }

    fun toggleMilestone(milestone: Milestone) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        val newCompleted = !milestone.completed
        val newMinutes = if (newCompleted) milestone.targetMinutes else milestone.completedMinutes
        viewModelScope.launch {
            familyRepository.updateMilestoneProgress(fam.id, milestone.id, newMinutes, newCompleted)
        }
    }

    fun saveProgressPhoto(
        subject: String,
        caption: String,
        thumbnailBase64: String,
        localFilePath: String?
    ) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.addProgressPhoto(
                familyId = fam.id,
                memberUids = fam.memberUids,
                subject = subject,
                caption = caption,
                thumbnailBase64 = thumbnailBase64,
                localFilePath = localFilePath
            )
            _isBusy.value = false
            _actionMessage.value = if (res.isSuccess) "Progress photo shared with family." else "Failed to upload photo."
        }
    }

    fun saveLessonPlan(
        lessonId: String? = null,
        subject: String,
        title: String,
        summary: String,
        steps: List<String>,
        estimatedMinutes: Int,
        completed: Boolean = false
    ) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            if (lessonId != null) {
                offlineRepository.saveLessonOfflineFirst(
                    familyId = fam.id,
                    memberUids = fam.memberUids,
                    lessonId = lessonId,
                    subject = subject,
                    title = title,
                    summary = summary,
                    steps = steps,
                    estimatedMinutes = estimatedMinutes,
                    completed = completed
                )
            } else {
                offlineRepository.saveLessonOfflineFirst(
                    familyId = fam.id,
                    memberUids = fam.memberUids,
                    subject = subject,
                    title = title,
                    summary = summary,
                    steps = steps,
                    estimatedMinutes = estimatedMinutes,
                    completed = completed
                )
            }
            _actionMessage.value = "Lesson plan saved for offline access."
        }
    }

    fun toggleLessonCompleted(lesson: OfflineLessonEntity) {
        saveLessonPlan(
            lessonId = lesson.id,
            subject = lesson.subject,
            title = lesson.title,
            summary = lesson.summary,
            steps = lesson.parsedSteps(),
            estimatedMinutes = lesson.estimatedMinutes,
            completed = !lesson.completed
        )
    }

    fun generateAndSaveActivityReport(periodLabel: String) {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        val sessionsList = studySessions.value
        val milestonesList = milestones.value
        val totalMin = sessionsList.sumOf { it.completedMinutes }
        val completedCount = sessionsList.count { it.status == "COMPLETED" }
        val distractions = sessionsList.sumOf { it.distractionCount } + _usageSummary.value.otherAppsOpenedCount
        val milestoneRate = if (milestonesList.isEmpty()) 100
        else ((milestonesList.count { it.completed } * 100) / milestonesList.size)

        val topSubject = sessionsList.groupBy { it.subject }
            .maxByOrNull { (_, list) -> list.sumOf { it.completedMinutes } }?.key ?: "General Study"

        val aiTip = (aiState.value as? UiState.Success)?.data?.parentInsight
            ?.takeIf { it.isNotBlank() }
            ?: "Keep consistent ${fam.defaultStudyMinutes}-minute study blocks with ${fam.defaultBreakMinutes}-minute breaks."

        val summaryText = buildString {
            append("${fam.studentName} logged $totalMin focus minutes across $completedCount completed sessions. ")
            append("Top subject: $topSubject. Milestone completion: $milestoneRate%. ")
            append("Distraction alerts recorded: $distractions. ")
            append("Recommendation: $aiTip")
        }

        viewModelScope.launch {
            offlineRepository.saveReportOfflineFirst(
                familyId = fam.id,
                memberUids = fam.memberUids,
                periodLabel = periodLabel,
                totalStudyMinutes = totalMin,
                sessionsCompleted = completedCount,
                distractionEvents = distractions,
                milestoneRatePercent = milestoneRate,
                summaryText = summaryText
            )
            _actionMessage.value = "Activity report saved locally & synced."
        }
    }

    fun generateAiRecommendations() {
        val fam = (activeFamilyState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _aiState.value = UiState.Loading
            val scheduleEval = SchoolScheduleEvaluator.evaluate(
                schoolStartMinutes = fam.schoolStartMinutes,
                schoolEndMinutes = fam.schoolEndMinutes,
                schoolDaysMask = fam.schoolDaysMask,
                autoLockDuringSchool = fam.autoLockDuringSchool,
                parentalControlEnabled = fam.parentalControlEnabled
            )
            val result = aiCoachRepository.generateStudyRecommendations(
                studentName = fam.studentName,
                sessions = studySessions.value,
                milestones = milestones.value,
                schoolWindowLabel = scheduleEval.formattedWindow,
                recentAppSwitches = _usageSummary.value.otherAppsOpenedCount
            )
            _aiState.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "Failed to generate AI recommendations.") }
            )
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackMsg: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("StumomVM", fallbackMsg, rootError)
                emit(UiState.Error(rootError.message ?: fallbackMsg))
            }

    private fun unwrapFirestoreOrThrow(error: Throwable, tag: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("StumomVM", "Error observing $tag", firestoreError ?: error)
    }
}
