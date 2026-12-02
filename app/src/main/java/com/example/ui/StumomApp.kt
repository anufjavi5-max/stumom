package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.PreferencesStore
import com.example.data.local.StumomDatabase
import com.example.data.remote.authStateFlow
import com.example.data.remote.attemptAutoSignIn
import com.example.data.remote.signOutUser
import com.example.data.repository.AiCoachRepository
import com.example.data.repository.FamilyRepository
import com.example.data.repository.OfflineRepository
import com.example.model.FamilySpace
import com.example.model.UiState
import com.example.model.UserRole
import com.example.system.SchoolScheduleEvaluator
import com.example.ui.components.ParentPinDialog
import com.example.ui.components.StudyLockOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FamilyPairingScreen
import com.example.ui.screens.LessonsAndReportsScreen
import com.example.ui.screens.ParentDashboardScreen
import com.example.ui.screens.ProgressPhotosScreen
import com.example.ui.screens.StudentFocusScreen
import com.example.ui.theme.StumomTheme
import com.example.viewmodel.StumomViewModel
import com.example.viewmodel.StudyTimerViewModel
import com.example.viewmodel.TimerPhase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_FOCUS = "focus"
private const val ROUTE_LESSONS = "lessons"
private const val ROUTE_PHOTOS = "photos"
private const val ROUTE_PARENT = "parent"

private data class StumomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private enum class PinPromptReason {
    SWITCH_TO_PARENT,
    UNLOCK_STUDY_LOCK,
    DISABLE_PARENTAL_CONTROL,
    END_SESSION_EARLY
}

@Composable
fun StumomApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val preferencesStore = remember(context) { PreferencesStore(context.applicationContext) }
    val localPrefs by preferencesStore.prefsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.LocalPrefsState()
    )

    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true },
                scope = scope
            )
        } else {
            autoSignInChecked = true
        }
    }

    StumomTheme(darkTheme = localPrefs.darkModeOverride ?: false) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (!autoSignInChecked) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (currentUser == null) {
                AuthScreen(onAuthSuccess = { autoSignInChecked = true })
            } else {
                val uid = currentUser!!.uid
                key(uid) {
                    AuthenticatedStumomShell(
                        currentUserId = uid,
                        onSignOut = {
                            signOutUser(credentialManager, scope)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedStumomShell(
    currentUserId: String,
    onSignOut: () -> Unit
) {
    val mainVm: StumomViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val famRepo = FamilyRepository(db)
                val dao = StumomDatabase.getInstance(app).stumomDao()
                val offRepo = OfflineRepository(app, dao, famRepo)
                val prefs = PreferencesStore(app)
                StumomViewModel(famRepo, offRepo, AiCoachRepository(), prefs, currentUserId)
            }
        }
    )

    val timerVm: StudyTimerViewModel = viewModel(
        key = "timer_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val famRepo = FamilyRepository(db)
                val dao = StumomDatabase.getInstance(app).stumomDao()
                val offRepo = OfflineRepository(app, dao, famRepo)
                val prefs = PreferencesStore(app)
                StudyTimerViewModel(famRepo, offRepo, prefs)
            }
        }
    )

    val familyState by mainVm.activeFamilyState.collectAsStateWithLifecycle()
    val isBusy by mainVm.isBusy.collectAsStateWithLifecycle()
    val actionMessage by mainVm.actionMessage.collectAsStateWithLifecycle()

    when (val state = familyState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }

        is UiState.Success -> {
            val family = state.data
            if (family == null) {
                FamilyPairingScreen(
                    isBusy = isBusy,
                    actionMessage = actionMessage,
                    onCreateFamily = { famName, stuName, pin, role ->
                        mainVm.createFamilySpace(famName, stuName, pin, role)
                    },
                    onJoinFamily = { code, role ->
                        mainVm.joinFamilyByCode(code, role)
                    },
                    onSignOut = onSignOut
                )
            } else {
                StumomWorkspace(
                    family = family,
                    mainVm = mainVm,
                    timerVm = timerVm,
                    onSignOut = onSignOut
                )
            }
        }

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StumomWorkspace(
    family: FamilySpace,
    mainVm: StumomViewModel,
    timerVm: StudyTimerViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val localPrefs by mainVm.localPrefs.collectAsStateWithLifecycle()
    val isOnline by mainVm.isOnline.collectAsStateWithLifecycle()
    val timerState by timerVm.state.collectAsStateWithLifecycle()
    val milestones by mainVm.milestones.collectAsStateWithLifecycle()
    val sessions by mainVm.studySessions.collectAsStateWithLifecycle()
    val photos by mainVm.progressPhotos.collectAsStateWithLifecycle()
    val offlineLessons by mainVm.offlineLessons.collectAsStateWithLifecycle()
    val offlineReports by mainVm.offlineReports.collectAsStateWithLifecycle()
    val aiState by mainVm.aiState.collectAsStateWithLifecycle()
    val usageSummary by mainVm.usageSummary.collectAsStateWithLifecycle()
    val actionMessage by mainVm.actionMessage.collectAsStateWithLifecycle()
    val isBusy by mainVm.isBusy.collectAsStateWithLifecycle()

    var pinPromptReason by remember { mutableStateOf<PinPromptReason?>(null) }
    var bypassAutoSchoolLockUntilRestart by remember { mutableStateOf(false) }

    val scheduleEval = remember(
        family.schoolStartMinutes,
        family.schoolEndMinutes,
        family.schoolDaysMask,
        family.autoLockDuringSchool,
        family.parentalControlEnabled
    ) {
        SchoolScheduleEvaluator.evaluate(
            schoolStartMinutes = family.schoolStartMinutes,
            schoolEndMinutes = family.schoolEndMinutes,
            schoolDaysMask = family.schoolDaysMask,
            autoLockDuringSchool = family.autoLockDuringSchool,
            parentalControlEnabled = family.parentalControlEnabled
        )
    }

    // Apply family default study/break durations when timer is idle
    LaunchedEffect(family.defaultStudyMinutes, family.defaultBreakMinutes) {
        timerVm.configureDurations(family.defaultStudyMinutes, family.defaultBreakMinutes)
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainVm.clearMessage()
    }

    // Detect backgrounding while Study Lock is active to log distraction alerts
    val isStudyLockActive = localPrefs.activeRole == UserRole.STUDENT &&
        family.parentalControlEnabled && (
            timerState.lockEngagedByTimer ||
                family.studyLockActive ||
                (scheduleEval.shouldAutoLockNow && !bypassAutoSchoolLockUntilRestart)
            )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isStudyLockActive, family.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && isStudyLockActive) {
                timerVm.recordDistractionEvent(family)
            } else if (event == Lifecycle.Event.ON_RESUME) {
                mainVm.refreshUsageStats(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val destinations = remember(localPrefs.activeRole) {
        buildList {
            add(StumomDestination(ROUTE_FOCUS, "Focus", Icons.Filled.Timer))
            add(StumomDestination(ROUTE_LESSONS, "Lessons", Icons.AutoMirrored.Filled.MenuBook))
            add(StumomDestination(ROUTE_PHOTOS, "Photos", Icons.Filled.CameraAlt))
            if (localPrefs.activeRole == UserRole.PARENT) {
                add(StumomDestination(ROUTE_PARENT, "Parent", Icons.Filled.AdminPanelSettings))
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_FOCUS

    if (isStudyLockActive) {
        StudyLockOverlay(
            studentName = family.studentName,
            timerState = timerState,
            scheduleEvaluation = scheduleEval,
            activeLessons = offlineLessons,
            onSnapProgressPhoto = {
                pinPromptReason = PinPromptReason.UNLOCK_STUDY_LOCK
            },
            onRequestParentUnlock = {
                pinPromptReason = PinPromptReason.UNLOCK_STUDY_LOCK
            },
            onToggleLessonDone = { lesson -> mainVm.toggleLessonCompleted(lesson) }
        )
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.School,
                                    contentDescription = "Stumom",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Stumom", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = if (localPrefs.activeRole == UserRole.PARENT) "Parent Mode" else "Student Mode",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    if (localPrefs.activeRole == UserRole.STUDENT) {
                                        pinPromptReason = PinPromptReason.SWITCH_TO_PARENT
                                    } else {
                                        mainVm.switchRole(UserRole.STUDENT)
                                        navController.navigate(ROUTE_FOCUS) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("role_switch_button")
                            ) {
                                Text(
                                    if (localPrefs.activeRole == UserRole.STUDENT) "Parent Mode" else "Student Mode"
                                )
                            }
                            IconButton(
                                onClick = {
                                    val nextDark = !(localPrefs.darkModeOverride ?: false)
                                    mainVm.setDarkModeOverride(nextDark)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.DarkMode, contentDescription = "Toggle theme")
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar {
                            destinations.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentRoute == dest.route,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_FOCUS) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail {
                            destinations.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentRoute == dest.route,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_FOCUS) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_FOCUS,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(ROUTE_FOCUS) {
                            StudentFocusScreen(
                                family = family,
                                timerState = timerState,
                                milestones = milestones,
                                isOnline = isOnline,
                                scheduleEvaluation = scheduleEval,
                                onSelectSubject = { timerVm.selectSubject(it) },
                                onConfigureDurations = { s, b -> timerVm.configureDurations(s, b) },
                                onStartStudy = { engageLock ->
                                    timerVm.startStudySession(family, engageLock, isOnline)
                                },
                                onPauseResume = { timerVm.pauseOrResume(family, isOnline) },
                                onEndEarlyWithPin = {
                                    if (family.parentalControlEnabled && timerState.phase == TimerPhase.STUDY) {
                                        pinPromptReason = PinPromptReason.END_SESSION_EARLY
                                    } else {
                                        timerVm.unlockAndEndEarly(family, isOnline)
                                    }
                                },
                                onToggleMilestone = { mainVm.toggleMilestone(it) },
                                onAddMilestone = { title, subj, mins ->
                                    mainVm.addMilestone(title, subj, mins)
                                },
                                onOpenCameraTab = {
                                    navController.navigate(ROUTE_PHOTOS) { launchSingleTop = true }
                                },
                                onCheckInLocation = { mainVm.triggerLocationCheckIn(context) }
                            )
                        }

                        composable(ROUTE_LESSONS) {
                            LessonsAndReportsScreen(
                                lessons = offlineLessons,
                                reports = offlineReports,
                                isOnline = isOnline,
                                onToggleLessonCompleted = { mainVm.toggleLessonCompleted(it) },
                                onAddLessonPlan = { subj, title, sum, steps, mins ->
                                    mainVm.saveLessonPlan(
                                        subject = subj,
                                        title = title,
                                        summary = sum,
                                        steps = steps,
                                        estimatedMinutes = mins
                                    )
                                },
                                onGenerateReport = { label ->
                                    mainVm.generateAndSaveActivityReport(label)
                                }
                            )
                        }

                        composable(ROUTE_PHOTOS) {
                            ProgressPhotosScreen(
                                photos = photos,
                                isBusy = isBusy,
                                onSaveProgressPhoto = { subj, cap, b64, path ->
                                    mainVm.saveProgressPhoto(subj, cap, b64, path)
                                }
                            )
                        }

                        composable(ROUTE_PARENT) {
                            ParentDashboardScreen(
                                family = family,
                                sessions = sessions,
                                milestones = milestones,
                                photos = photos,
                                aiState = aiState,
                                usageSummary = usageSummary,
                                isOnline = isOnline,
                                scheduleEvaluation = scheduleEval,
                                onCheckInLocation = { mainVm.triggerLocationCheckIn(context) },
                                onToggleLiveTracking = { active -> mainVm.setLiveTracking(context, active) },
                                onGenerateAiInsights = { mainVm.generateAiRecommendations() },
                                onApplyAiCadence = { studyMin, breakMin ->
                                    mainVm.updateSchoolSchedule(
                                        startMinutes = family.schoolStartMinutes,
                                        endMinutes = family.schoolEndMinutes,
                                        daysMask = family.schoolDaysMask,
                                        autoLockDuringSchool = family.autoLockDuringSchool,
                                        defaultStudyMinutes = studyMin,
                                        defaultBreakMinutes = breakMin
                                    )
                                },
                                onGenerateReport = {
                                    mainVm.generateAndSaveActivityReport("Parent Review Summary")
                                },
                                onSaveSchedule = { start, end, mask, autoLock, studyMin, breakMin ->
                                    mainVm.updateSchoolSchedule(start, end, mask, autoLock, studyMin, breakMin)
                                },
                                onRequestToggleParentalControl = { targetEnabled ->
                                    if (!targetEnabled) {
                                        pinPromptReason = PinPromptReason.DISABLE_PARENTAL_CONTROL
                                    } else {
                                        mainVm.setParentalControlEnabled(true)
                                    }
                                },
                                onToggleRemoteStudyLock = { active ->
                                    mainVm.setRemoteStudyLock(active)
                                },
                                onUpdateParentPin = { newPin ->
                                    mainVm.updateParentPin(newPin)
                                },
                                onRefreshUsageStats = {
                                    mainVm.refreshUsageStats(context)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pinPromptReason?.let { reason ->
        val (title, subtitle, confirmLabel) = when (reason) {
            PinPromptReason.SWITCH_TO_PARENT -> Triple(
                "Enter Parent PIN",
                "Enter your Parent PIN to open the Parent Dashboard & controls.",
                "Open Parent Mode"
            )
            PinPromptReason.UNLOCK_STUDY_LOCK -> Triple(
                "Unlock Study Lock",
                "Enter Parent PIN to exit Study Lock early.",
                "Unlock"
            )
            PinPromptReason.DISABLE_PARENTAL_CONTROL -> Triple(
                "Turn Off Parental Control",
                "Enter Parent PIN to switch off parental control mode and app restrictions.",
                "Switch Off"
            )
            PinPromptReason.END_SESSION_EARLY -> Triple(
                "End Study Session Early",
                "Enter Parent PIN to stop the active focus timer.",
                "End Session"
            )
        }

        ParentPinDialog(
            title = title,
            subtitle = subtitle,
            confirmLabel = confirmLabel,
            onDismiss = { pinPromptReason = null },
            onVerifyPin = { pin -> mainVm.verifyParentPin(pin) },
            onPinVerified = {
                pinPromptReason = null
                when (reason) {
                    PinPromptReason.SWITCH_TO_PARENT -> {
                        mainVm.switchRole(UserRole.PARENT)
                        navController.navigate(ROUTE_PARENT) { launchSingleTop = true }
                    }
                    PinPromptReason.UNLOCK_STUDY_LOCK -> {
                        bypassAutoSchoolLockUntilRestart = true
                        mainVm.setRemoteStudyLock(false)
                        timerVm.unlockAndEndEarly(family, isOnline)
                    }
                    PinPromptReason.DISABLE_PARENTAL_CONTROL -> {
                        mainVm.setParentalControlEnabled(false)
                    }
                    PinPromptReason.END_SESSION_EARLY -> {
                        timerVm.unlockAndEndEarly(family, isOnline)
                    }
                }
            }
        )
    }
}
