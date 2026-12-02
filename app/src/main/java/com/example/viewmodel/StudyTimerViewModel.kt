package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesStore
import com.example.data.repository.FamilyRepository
import com.example.data.repository.OfflineRepository
import com.example.model.FamilySpace
import com.example.model.SessionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class TimerPhase {
    IDLE,
    STUDY,
    BREAK,
    PAUSED,
    COMPLETED
}

data class TimerUiState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val subject: String = "Mathematics",
    val plannedStudyMinutes: Int = 25,
    val plannedBreakMinutes: Int = 5,
    val remainingSeconds: Int = 25 * 60,
    val totalPhaseSeconds: Int = 25 * 60,
    val distractionCount: Int = 0,
    val activeSessionId: String? = null,
    val lockEngagedByTimer: Boolean = false,
    val prePausePhase: TimerPhase = TimerPhase.STUDY
)

class StudyTimerViewModel(
    private val familyRepository: FamilyRepository,
    private val offlineRepository: OfflineRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _state = MutableStateFlow(TimerUiState())
    val state: StateFlow<TimerUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null

    fun selectSubject(subject: String) {
        _state.update { it.copy(subject = subject) }
    }

    fun configureDurations(studyMinutes: Int, breakMinutes: Int) {
        val current = _state.value
        if (current.phase == TimerPhase.IDLE || current.phase == TimerPhase.COMPLETED) {
            val cleanStudy = studyMinutes.coerceIn(5, 180)
            val cleanBreak = breakMinutes.coerceIn(1, 60)
            _state.update {
                it.copy(
                    plannedStudyMinutes = cleanStudy,
                    plannedBreakMinutes = cleanBreak,
                    remainingSeconds = cleanStudy * 60,
                    totalPhaseSeconds = cleanStudy * 60,
                    phase = TimerPhase.IDLE
                )
            }
        }
    }

    fun startStudySession(family: FamilySpace, engageStudyLock: Boolean, isOnline: Boolean) {
        val current = _state.value
        val totalSec = current.plannedStudyMinutes * 60

        _state.update {
            it.copy(
                phase = TimerPhase.STUDY,
                remainingSeconds = totalSec,
                totalPhaseSeconds = totalSec,
                distractionCount = 0,
                lockEngagedByTimer = engageStudyLock && family.parentalControlEnabled
            )
        }

        viewModelScope.launch {
            if (engageStudyLock && family.parentalControlEnabled) {
                preferencesStore.setLocalStudyLock(true)
                familyRepository.updateFamilyControls(family.id, mapOf("studyLockActive" to true))
            }
            if (isOnline) {
                familyRepository.createStudySession(
                    familyId = family.id,
                    memberUids = family.memberUids,
                    subject = current.subject,
                    plannedMinutes = current.plannedStudyMinutes,
                    breakMinutes = current.plannedBreakMinutes,
                    lockTriggered = engageStudyLock
                ).onSuccess { sessionId ->
                    _state.update { it.copy(activeSessionId = sessionId) }
                }
            }
        }

        startTicker(family, isOnline)
    }

    fun pauseOrResume(family: FamilySpace, isOnline: Boolean) {
        val current = _state.value
        if (current.phase == TimerPhase.STUDY || current.phase == TimerPhase.BREAK) {
            tickerJob?.cancel()
            _state.update { it.copy(phase = TimerPhase.PAUSED, prePausePhase = current.phase) }
        } else if (current.phase == TimerPhase.PAUSED) {
            _state.update { it.copy(phase = current.prePausePhase) }
            startTicker(family, isOnline)
        }
    }

    fun recordDistractionEvent(family: FamilySpace?) {
        val current = _state.value
        if (current.phase != TimerPhase.STUDY && !current.lockEngagedByTimer) return
        val nextCount = current.distractionCount + 1
        _state.update { it.copy(distractionCount = nextCount) }

        val fam = family ?: return
        val sessionId = current.activeSessionId ?: return
        val elapsedMinutes = ((current.totalPhaseSeconds - current.remainingSeconds) / 60).coerceAtLeast(0)
        viewModelScope.launch {
            familyRepository.updateStudySession(
                familyId = fam.id,
                sessionId = sessionId,
                completedMinutes = elapsedMinutes,
                status = SessionStatus.ACTIVE,
                distractionCount = nextCount
            )
        }
    }

    fun unlockAndEndEarly(family: FamilySpace?, isOnline: Boolean) {
        tickerJob?.cancel()
        val current = _state.value
        val elapsedMinutes = ((current.totalPhaseSeconds - current.remainingSeconds) / 60).coerceAtLeast(0)

        viewModelScope.launch {
            preferencesStore.setLocalStudyLock(false)
            if (family != null) {
                familyRepository.updateFamilyControls(family.id, mapOf("studyLockActive" to false))
                val sessionId = current.activeSessionId
                if (sessionId != null && isOnline) {
                    familyRepository.updateStudySession(
                        familyId = family.id,
                        sessionId = sessionId,
                        completedMinutes = elapsedMinutes,
                        status = SessionStatus.INTERRUPTED,
                        distractionCount = current.distractionCount
                    )
                } else if (elapsedMinutes > 0) {
                    offlineRepository.queuePendingStudyLog(
                        familyId = family.id,
                        subject = current.subject,
                        plannedMinutes = current.plannedStudyMinutes,
                        completedMinutes = elapsedMinutes,
                        breakMinutes = current.plannedBreakMinutes,
                        status = SessionStatus.INTERRUPTED,
                        distractionCount = current.distractionCount,
                        lockTriggered = current.lockEngagedByTimer
                    )
                }
            }
        }

        _state.update {
            it.copy(
                phase = TimerPhase.IDLE,
                remainingSeconds = it.plannedStudyMinutes * 60,
                totalPhaseSeconds = it.plannedStudyMinutes * 60,
                lockEngagedByTimer = false,
                activeSessionId = null
            )
        }
    }

    private fun startTicker(family: FamilySpace, isOnline: Boolean) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val current = _state.value
                if (current.remainingSeconds > 1) {
                    _state.update { it.copy(remainingSeconds = it.remainingSeconds - 1) }
                } else {
                    if (current.phase == TimerPhase.STUDY) {
                        completeStudyPhase(family, isOnline)
                    } else if (current.phase == TimerPhase.BREAK) {
                        completeBreakPhase()
                        break
                    }
                }
            }
        }
    }

    private suspend fun completeStudyPhase(family: FamilySpace, isOnline: Boolean) {
        val current = _state.value
        val sessionId = current.activeSessionId
        if (sessionId != null && isOnline) {
            familyRepository.updateStudySession(
                familyId = family.id,
                sessionId = sessionId,
                completedMinutes = current.plannedStudyMinutes,
                status = SessionStatus.COMPLETED,
                distractionCount = current.distractionCount
            )
        } else {
            offlineRepository.queuePendingStudyLog(
                familyId = family.id,
                subject = current.subject,
                plannedMinutes = current.plannedStudyMinutes,
                completedMinutes = current.plannedStudyMinutes,
                breakMinutes = current.plannedBreakMinutes,
                status = SessionStatus.COMPLETED,
                distractionCount = current.distractionCount,
                lockTriggered = current.lockEngagedByTimer
            )
        }

        preferencesStore.setLocalStudyLock(false)
        familyRepository.updateFamilyControls(family.id, mapOf("studyLockActive" to false))

        val breakSec = current.plannedBreakMinutes * 60
        _state.update {
            it.copy(
                phase = TimerPhase.BREAK,
                remainingSeconds = breakSec,
                totalPhaseSeconds = breakSec,
                lockEngagedByTimer = false,
                activeSessionId = null
            )
        }
    }

    private fun completeBreakPhase() {
        tickerJob?.cancel()
        _state.update {
            it.copy(
                phase = TimerPhase.COMPLETED,
                remainingSeconds = 0,
                lockEngagedByTimer = false
            )
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        super.onCleared()
    }
}
