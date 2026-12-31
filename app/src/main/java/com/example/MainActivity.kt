package com.example

import com.example.model.withPausedProgress

import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.data.SampleData
import com.example.model.GeneratedMockTest
import com.example.model.MockTestAttemptRecord
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.PracticeSectionType
import com.example.ui.screens.*
import com.example.ui.screens.voice.VoiceLearningScreen
import com.example.voice.model.VoiceModuleType
import com.example.ui.theme.LocalAppConfig
import com.example.ui.theme.SyllabusProTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private fun pdfRouteIdentity(
    pdfUrl: String,
    pdfTitle: String,
    subjectId: String,
    unitId: String,
    topicId: String
): String {
    val identity = listOf(pdfUrl, pdfTitle, subjectId, unitId, topicId).joinToString("\u0000")
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

sealed class AppScreen {
    abstract val routeKey: String

    data object LanguageOnboarding : AppScreen() {
        override val routeKey: String = "language_onboarding"
    }

    data object Home : AppScreen() {
        override val routeKey: String = "home"
    }

    /**
     * Level 1 -> Level 2: Full-screen Units page for the selected Subject.
     */
    data class SyllabusExplorer(
        val subjectId: String,
        val fallbackSubject: Subject? = null
    ) : AppScreen() {
        constructor(subject: Subject, initialUnit: UnitModel? = null) : this(
            subjectId = subject.id,
            fallbackSubject = subject
        )

        override val routeKey: String = "units_$subjectId"
    }

    /**
     * Level 2 -> Level 3: Full-screen Topics page for the selected Unit.
     */
    data class UnitTopics(
        val subjectId: String,
        val unitId: String,
        val fallbackSubject: Subject? = null,
        val fallbackUnit: UnitModel? = null
    ) : AppScreen() {
        constructor(subject: Subject, unit: UnitModel) : this(
            subjectId = subject.id,
            unitId = unit.id,
            fallbackSubject = subject,
            fallbackUnit = unit
        )

        override val routeKey: String = "topics_${subjectId}_$unitId"
    }

    /**
     * Level 3 -> Level 4: Full-screen Sets page for the selected Topic.
     */
    data class TopicSets(
        val subjectId: String,
        val unitId: String,
        val topicId: String,
        val fallbackSubject: Subject? = null,
        val fallbackUnit: UnitModel? = null,
        val fallbackTopic: TopicModel? = null
    ) : AppScreen() {
        constructor(subject: Subject, unit: UnitModel, topic: TopicModel) : this(
            subjectId = subject.id,
            unitId = unit.id,
            topicId = topic.id,
            fallbackSubject = subject,
            fallbackUnit = unit,
            fallbackTopic = topic
        )

        override val routeKey: String = "sets_${subjectId}_${unitId}_$topicId"
    }

    /**
     * Level 4 -> Level 5: Full-screen Subtopics page for the selected Set.
     */
    data class SetSubtopics(
        val subjectId: String,
        val unitId: String,
        val topicId: String,
        val setId: String,
        val setNumber: Int = 1,
        val setTitle: String = "",
        val fallbackSubject: Subject? = null,
        val fallbackUnit: UnitModel? = null,
        val fallbackTopic: TopicModel? = null
    ) : AppScreen() {
        override val routeKey: String = "subtopics_${subjectId}_${unitId}_${topicId}_$setId"
    }

    /**
     * Level 5 -> Dedicated Content/Detail Screen: Full-screen Practice Arena for the selected Subtopic or Set.
     */
    data class PracticeArena(
        val subjectId: String,
        val unitId: String,
        val topicId: String,
        val setName: String,
        val setId: String = "",
        val subtopicId: String = "",
        val subtopicTitle: String = "",
        val preloadedQuestions: List<Question> = emptyList(),
        val sectionType: PracticeSectionType? = null,
        val initialQuestionIndex: Int = 0,
        val preserveQuestionOrder: Boolean = false
    ) : AppScreen() {
        override val routeKey: String =
            "practice_${subjectId}_${unitId}_${topicId}_${setId}_${subtopicId}_${sectionType?.name ?: "default"}_${setName}_$initialQuestionIndex"
    }


    data class Result(
        val subjectId: String = "",
        val unitId: String = "",
        val topicId: String = "",
        val setName: String = "",
        val setId: String = "",
        val subtopicId: String = "",
        val subtopicTitle: String = "",
        val questions: List<Question> = emptyList(),
        val userAnswers: Map<String, String> = emptyMap(),
        val correctCount: Int = 0,
        val wrongCount: Int = 0,
        val score: Double = 0.0,
        val timeSpent: Long = 0L
    ) : AppScreen() {
        override val routeKey: String = "result_${subjectId}_${unitId}_${topicId}_${setId}_${subtopicId}_${correctCount}_${wrongCount}_${score.toInt()}"
    }

    data object Subscription : AppScreen() {
        override val routeKey: String = "subscription"
    }

    data class PaymentGateway(
        val planId: String,
        val isOneDayPass: Boolean = false
    ) : AppScreen() {
        override val routeKey: String = "payment_gateway_$planId$isOneDayPass"
    }

    data object Login : AppScreen() {
        override val routeKey: String = "login"
    }

    data object AdminDashboard : AppScreen() {
        override val routeKey: String = "admin_dashboard"
    }

    data object Profile : AppScreen() {
        override val routeKey: String = "profile"
    }

    data object SavedQuestions : AppScreen() {
        override val routeKey: String = "saved_questions"
    }

    data object Notifications : AppScreen() {
        override val routeKey: String = "notifications"
    }

    data object CurrentAffairs : AppScreen() {
        override val routeKey: String = "current_affairs"
    }






    data object MockTestGenerator : AppScreen() {
        override val routeKey: String = "mock_test_generator"
    }

    data object AvailableMockTests : AppScreen() {
        override val routeKey: String = "available_mock_tests"
    }

    data class FullLengthMockTest(
        val testId: String,
        val testTitle: String,
        val timeMinutes: Int
    ) : AppScreen() {
        override val routeKey: String = "full_mock_$testId"
    }

    data class MockTestResult(
        val testId: String
    ) : AppScreen() {
        override val routeKey: String = "mock_test_result_$testId"
    }

    data object MockTests : AppScreen() {
        override val routeKey: String = "mock_tests"
    }

    data object Performance : AppScreen() {
        override val routeKey: String = "performance"
    }

    data object Leaderboard : AppScreen() {
        override val routeKey: String = "leaderboard"
    }

    data object ContactUs : AppScreen() {
        override val routeKey: String = "contact_us"
    }

    data object HelpSupport : AppScreen() {
        override val routeKey: String = "help_support"
    }

    data class LegalSupport(val initialSection: String? = null) : AppScreen() {
        override val routeKey: String = "legal_support_${initialSection ?: "default"}"
    }

    data object FontStudio : AppScreen() {
        override val routeKey: String = "font_studio"
    }

    data object Settings : AppScreen() {
        override val routeKey: String = "settings"
    }

    data object AnimationStudio : AppScreen() {
        override val routeKey: String = "animation_studio"
    }

    data object CardDesignStudio : AppScreen() {
        override val routeKey: String = "card_design_studio"
    }

    data class PdfViewer(
        val pdfUrl: String,
        val pdfTitle: String,
        val subjectId: String = "",
        val unitId: String = "",
        val topicId: String = "",
        val fallbackSubject: Subject? = null,
        val fallbackUnit: UnitModel? = null,
        val fallbackTopic: TopicModel? = null
    ) : AppScreen() {
        override val routeKey: String = "pdf_viewer_${pdfRouteIdentity(pdfUrl, pdfTitle, subjectId, unitId, topicId)}"
    }

    data class WebUrlReader(
        val urlDocId: String,
        val isUniversalCa: Boolean = false,
        val fallbackUrlDoc: com.example.model.WebUrlContentModel? = null,
        val levelLabel: String = "ARTICLE"
    ) : AppScreen() {
        override val routeKey: String = "web_url_reader_${urlDocId}_$isUniversalCa"
    }

    data class VoiceLearning(
        val moduleName: String = "AUDIO_LESSONS",
        val subjectId: String? = null,
        val unitId: String? = null,
        val topicId: String? = null
    ) : AppScreen() {
        override val routeKey: String = "voice_learning_${moduleName}_${subjectId ?: "all"}_${unitId ?: "all"}_${topicId ?: "all"}"
    }
}

class MainActivity : ComponentActivity() {
    private var hasCompletedInitialStart = false

    override fun onStart() {
        super.onStart()
        if (hasCompletedInitialStart &&
            com.example.util.SubscriptionAdManager.canShowAppOpenNow()
        ) {
            com.example.util.SubscriptionAdManager.showAppOpenAdIfEligible(this) {
                com.example.util.SubscriptionAdManager.preloadAppOpenAd(this)
            }
        }
        hasCompletedInitialStart = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run first — before any Firebase Auth, Firestore, or ViewModel call —
        // so any FIREBASE_APPCHECK_DEBUG_TOKEN intent extra is committed synchronously.
        com.example.util.configureAppCheck(this, intent)
        (application as? AppApplication)?.startFirebaseServicesAfterAppCheck()

        // Ensure ViewTree lifecycle, saved state, and view model store owners are explicitly bound to window.decorView
        window.decorView.let { decorView ->
            decorView.setViewTreeLifecycleOwner(this)
            decorView.setViewTreeSavedStateRegistryOwner(this)
            decorView.setViewTreeViewModelStoreOwner(this)
        }

        try {
            SampleData.initializeWithContext(this)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "SampleData init error", t)
        }
        try {
            com.example.util.PaymentGatewayManagementManager.init(this)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "PaymentGateway init error", t)
        }
        val configuredAppId = if (BuildConfig.TENANT_ID != "tenant_default") {
            BuildConfig.TENANT_ID
        } else {
            BuildConfig.APPLICATION_ID
        }
        try {
            com.example.repository.AppConfigRepository.getInstance()
                .initializeWithContext(this, configuredAppId)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "AppConfigRepository init error", t)
        }
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try { com.example.util.UnicodeFontStudioManager.init(this@MainActivity) } catch (_: Throwable) {}
            try { com.example.util.TypographyStudioManager.init(this@MainActivity) } catch (_: Throwable) {}
            try { com.example.ui.theme.LuxuryFontStudioManager.init(this@MainActivity) } catch (_: Throwable) {}
            try { com.example.util.AnimationConfigManager.initialize(this@MainActivity) } catch (_: Throwable) {}
            try { com.example.util.UserPersonalSettingsManager.initialize(this@MainActivity) } catch (_: Throwable) {}
            try { com.example.util.SubscriptionAdManager.initialize(this@MainActivity) } catch (_: Throwable) {}
        }
        enableEdgeToEdge()
        setContent {
            val appConfigRepository = remember { com.example.repository.AppConfigRepository.getInstance() }
            val appConfig by appConfigRepository.currentAppConfig.collectAsStateWithLifecycle()
            val shouldShowAds by com.example.util.SubscriptionAdManager.shouldShowAds.collectAsStateWithLifecycle()
            val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()
            val rootBgColor = if (isDarkTheme) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color(0xFFF8FAFC)

            LaunchedEffect(shouldShowAds) {
                if (shouldShowAds && com.example.util.SubscriptionAdManager.canInitializeMobileAds()) {
                    com.example.util.AdMobConsentManager.gatherConsent(this@MainActivity) { allowed ->
                        if (allowed || com.example.util.AdMobConfigProvider.isDebugBuild()) {
                            com.example.util.SubscriptionAdManager.preloadAppOpenAd(this@MainActivity)
                        }
                    }
                }
            }

            CompositionLocalProvider(
                LocalAppConfig provides appConfig
            ) {
                SyllabusProTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = rootBgColor
                    ) {
                        AppNavigationHost()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.example.util.configureAppCheck(this, intent)
    }
}

@Composable
fun AppNavigationHost() {
    val context = LocalContext.current
    val appConfig = LocalAppConfig.current
    val coroutineScope = rememberCoroutineScope()
    val firebaseAuth: com.google.firebase.auth.FirebaseAuth? = remember {
        try {
            com.example.util.FirebaseSyncManager.auth
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "FirebaseAuth init error", t)
            null
        }
    }
    val centralAuth: com.google.firebase.auth.FirebaseAuth? = remember(context) {
        try {
            com.example.util.CentralIdentityAuthManager.getAuth(context)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "CentralIdentityAuth init error", t)
            null
        }
    }
    val (initialScreen, initialHistory, needsAdminSessionRestore) = remember {
        try {
            val appContext = context.applicationContext
            val startupAppId = com.example.data.SampleData.currentActiveAppId.value
            com.example.util.MultilingualExamManager.initialize(appContext, startupAppId)
            com.example.util.ExamConsolidationMigrationEngine.loadPersistedState(appContext)
            com.example.data.MultilingualSampleContentSeeder.seedIfNeeded(startupAppId)

            val defaultUser = firebaseAuth?.currentUser?.takeUnless { it.isAnonymous }
            val centralUser = com.example.util.CentralIdentityAuthManager.currentUserOrNull()
            val isVerifiedAdminUser = com.example.util.AdminFirebaseAuthManager
                .isActiveVerifiedSingleAdminUser(appContext, defaultUser)
            val hasVerifiedAdmin = defaultUser != null &&
                com.example.util.AdminSessionManager.hasActiveVerifiedAdminSession(
                    context = appContext,
                    currentFirebaseUid = defaultUser.uid
                )
            val activeUser = centralUser ?: defaultUser
            val isTenantValid = isVerifiedAdminUser ||
                (activeUser != null && com.example.util.TenantAuthManager.isUserValidForActiveTenant(activeUser, startupAppId, appContext))
            val hasValidAppSession = com.example.data.SampleData.hasValidSession(appContext) || hasVerifiedAdmin

            if (activeUser != null && hasValidAppSession && isTenantValid) {
                if (hasVerifiedAdmin) {
                    SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
                        role = com.example.model.UserRole.ADMIN,
                        isLoggedIn = true
                    )
                }
                Triple<AppScreen, List<AppScreen>, Boolean>(AppScreen.Home, emptyList(), hasVerifiedAdmin)
            } else {
                if (!hasVerifiedAdmin && com.example.util.AdminSessionManager.isAdminLoggedIn(appContext)) {
                    com.example.util.AdminSessionManager.setAdminLoggedIn(appContext, false)
                }
                if (firebaseAuth != null) {
                    com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                        auth = firebaseAuth,
                        context = appContext,
                        appIdOverride = startupAppId
                    )
                }
                if (centralUser != null && !com.example.util.TenantAuthManager.isUserValidForActiveTenant(centralUser, startupAppId, appContext)) {
                    com.example.util.CentralIdentityAuthManager.signOutIfInitialized()
                }
                com.example.util.NavigationStateSaver.clearLastScreen(appContext)
                Triple<AppScreen, List<AppScreen>, Boolean>(AppScreen.Login, emptyList(), false)
            }
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Startup session initialization error", t)
            Triple<AppScreen, List<AppScreen>, Boolean>(AppScreen.Login, emptyList(), false)
        }
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    var currentScreen by remember { mutableStateOf<AppScreen>(initialScreen) }
    var screenHistory by remember { mutableStateOf<List<AppScreen>>(initialHistory) }
    var isNavigatingForward by remember { mutableStateOf(true) }
    var lastNavigationTimeMs by remember { mutableLongStateOf(0L) }
    var lastNavigatedRouteKey by remember { mutableStateOf("") }
    var homeDrawerOpenInBackstack by remember { mutableStateOf(false) }
    var reopenHomeDrawerNow by remember { mutableStateOf(false) }

    fun navigateTo(screen: AppScreen) {
        val now = SystemClock.elapsedRealtime()
        // Prevent duplicate destinations or concurrent race transitions from rapid multi-touch taps
        if (currentScreen.routeKey == screen.routeKey) return
        if (lastNavigatedRouteKey == screen.routeKey && (now - lastNavigationTimeMs) < 80L) return

        lastNavigationTimeMs = now
        lastNavigatedRouteKey = screen.routeKey
        isNavigatingForward = true
        val updatedHistory = (screenHistory + currentScreen)
            .filter { it.routeKey != screen.routeKey }
        screenHistory = updatedHistory
        currentScreen = screen
    }

    fun goBack() {
        val now = SystemClock.elapsedRealtime()
        if ((now - lastNavigationTimeMs) < 180L) return
        lastNavigationTimeMs = now
        val poppedScreen = currentScreen
        val last = screenHistory.lastOrNull()
        isNavigatingForward = false
        lastNavigatedRouteKey = ""
        if (last != null) {
            screenHistory = screenHistory.dropLast(1)
            if (last == AppScreen.Home && homeDrawerOpenInBackstack) {
                reopenHomeDrawerNow = true
                homeDrawerOpenInBackstack = false
            }
            currentScreen = last
            saveableStateHolder.removeState(poppedScreen.routeKey)
        } else if (currentScreen != AppScreen.Home) {
            if (homeDrawerOpenInBackstack) {
                reopenHomeDrawerNow = true
                homeDrawerOpenInBackstack = false
            }
            currentScreen = AppScreen.Home
            saveableStateHolder.removeState(poppedScreen.routeKey)
        }
    }

    fun navigateToHome() {
        homeDrawerOpenInBackstack = false
        reopenHomeDrawerNow = false
        lastNavigatedRouteKey = ""
        lastNavigationTimeMs = SystemClock.elapsedRealtime()
        if (currentScreen != AppScreen.Home || screenHistory.isNotEmpty()) {
            val routeKeysToClear = (screenHistory + currentScreen)
                .filter { it != AppScreen.Home }
                .map { it.routeKey }
                .distinct()
            isNavigatingForward = false
            screenHistory = emptyList()
            currentScreen = AppScreen.Home
            routeKeysToClear.forEach { key ->
                saveableStateHolder.removeState(key)
            }
        }
    }

    val activeAppId by SampleData.currentActiveAppId
    val database = remember { com.example.db.AppDatabase.getDatabase(context) }
    val appRepository = remember(activeAppId) { com.example.repository.AppRepository(database, activeAppId) }
    val leaderboardRepository = remember { com.example.repository.LeaderboardRepository.getInstance(context) }

    val bookmarkedQuestions by appRepository.allBookmarks.collectAsStateWithLifecycle()
    val allTestResults by appRepository.allTestResults.collectAsStateWithLifecycle()
    val persistedMockTests by appRepository.allMockTests.collectAsStateWithLifecycle()
    val persistedQuestions by appRepository.allQuestions.collectAsStateWithLifecycle()
    val persistedSubjects by appRepository.cachedSubjectsFlow.collectAsStateWithLifecycle()

    // Restore persisted Room subjects into SampleData state off main thread without overwriting newer local edits
    LaunchedEffect(persistedSubjects, activeAppId) {
        if (persistedSubjects.isNotEmpty()) {
            try {
                withContext(Dispatchers.Default) {
                    // The merge reads persistence metadata and walks the full syllabus hierarchy.
                    // Keep that work off the UI thread; the method commits its Compose state in a
                    // mutable snapshot once the merge is complete.
                    SampleData.mergeRemoteSubjectsForApp(
                        appId = activeAppId,
                        remoteSubjects = persistedSubjects,
                        preserveLocalDirty = true
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Failed to merge persisted subjects", t)
            }
        }
    }

    var lastSavedQuestionCount by remember(activeAppId) { mutableIntStateOf(-1) }
    var isInitialQuestionsLoadedFromDb by remember(activeAppId) { mutableStateOf(false) }

    // Restore persisted Room questions into SampleData state ONCE on launch (even when Room starts empty)
    LaunchedEffect(persistedQuestions, activeAppId) {
        if (!isInitialQuestionsLoadedFromDb) {
            isInitialQuestionsLoadedFromDb = true
            try {
                if (persistedQuestions.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        val (addedCount, _) = com.example.util.FirebaseSyncManager.mergeQuestionsIntoSampleDataFast(persistedQuestions)
                        com.example.util.FirebaseSyncManager.reconcileSubjectsFromRemoteQuestions(activeAppId, persistedQuestions)
                        withContext(Dispatchers.Main) {
                            lastSavedQuestionCount = SampleData.questionsState.size
                        }
                        if (addedCount > 0) {
                            com.example.util.FirebaseSyncManager.publishLocalAdminContentToGlobalFirestore(activeAppId)
                        }
                    }
                } else {
                    lastSavedQuestionCount = SampleData.questionsState.size
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Failed to restore persisted questions", t)
                lastSavedQuestionCount = SampleData.questionsState.size
            }
        }
    }

    // Sync persisted Room test results into SampleData state for cross-screen consistency
    LaunchedEffect(allTestResults) {
        if (allTestResults.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                val existingIds = SampleData.testResultsState.map { it.id }.toSet()
                val newResults = allTestResults.filter { !existingIds.contains(it.id) }
                if (newResults.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        SampleData.testResultsState.addAll(0, newResults)
                    }
                }
            }
        }
    }

    LaunchedEffect(persistedMockTests, activeAppId) {
        if (persistedMockTests.isNotEmpty()) {
            val currentMockTests = withContext(Dispatchers.Default) {
                SampleData.generatedMockTestsState.toList()
            }
            val mergedMockTests = withContext(Dispatchers.Default) {
                SampleData.mergePersistedGeneratedMockTests(currentMockTests, persistedMockTests)
            }
            if (mergedMockTests != currentMockTests) {
                withContext(Dispatchers.Main) {
                    androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                        SampleData.generatedMockTestsState.clear()
                        SampleData.generatedMockTestsState.addAll(mergedMockTests)
                    }
                }
            }
        }
    }

    val adminSessionVersion by com.example.util.AdminSessionManager.sessionVersion.collectAsStateWithLifecycle()
    val isAdminPortalActive = (adminSessionVersion >= 0) &&
        currentScreen is AppScreen.AdminDashboard &&
        com.example.util.AdminSessionManager.isAdminLoggedIn(context)
    SideEffect {
        SampleData.isInAdminPortalState.value = isAdminPortalActive
    }

    var hasSyncedQuestionsForApp by remember(activeAppId) { mutableStateOf(false) }
    var questionFetchRetry by remember(activeAppId) { mutableIntStateOf(0) }

    LaunchedEffect(activeAppId) {
        try {
            com.example.util.FirebaseSyncManager.fetchTenantAuthConfigsFromFirestore(activeAppId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            android.util.Log.w("MainActivity", "Tenant auth config fetch error for $activeAppId", t)
        }
    }

    LaunchedEffect(
        activeAppId,
        SampleData.userProfileState.value.isLoggedIn,
        SampleData.userProfileState.value.email
    ) {
        try {
            com.example.util.UserPersonalSettingsManager.initialize(context)
            com.example.util.TypographyStudioManager.init(context)
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "Personal settings sync init notice for $activeAppId: ${e.message}")
        }
    }

    val currentUserEmail = SampleData.userProfileState.value.email
    val isUserLoggedIn = SampleData.userProfileState.value.isLoggedIn
    val isUserPro = SampleData.userProfileState.value.isProSubscribed
    LaunchedEffect(activeAppId, isUserLoggedIn, currentUserEmail) {
        try {
            com.example.util.PurchaseObserver.initialize(context, activeAppId)
            com.example.util.FirebaseSyncManager.fetchNotificationsFromFirestore(activeAppId, context)
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "PurchaseObserver/Notifications sync init notice for $activeAppId: ${e.message}")
        }
    }
    LaunchedEffect(activeAppId, isAdminPortalActive, isUserLoggedIn, currentUserEmail, isUserPro) {
        try {
            com.example.util.FirebaseSyncManager.startMasterAdminConfigSync(
                appId = activeAppId,
                coroutineScope = coroutineScope
            )
            // Re-fetch authoritative syllabus + questions when auth/admin/VIP state changes
            if (hasSyncedQuestionsForApp) {
                hasSyncedQuestionsForApp = false
                questionFetchRetry = 0
            }
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Failed to start tenant data synchronization for $activeAppId", e)
        }
    }

    LaunchedEffect(activeAppId, questionFetchRetry) {
        if (hasSyncedQuestionsForApp) return@LaunchedEffect

        val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
        com.example.util.FirebaseSyncManager.fetchQuestionsAndSyncMetrics(activeAppId, context) { success, count, message ->
            if (success) {
                android.util.Log.d("MainActivity", "Question sync for $activeAppId: $message ($count)")
            } else {
                android.util.Log.w("MainActivity", "Question sync failed for $activeAppId: $message")
            }
            result.complete(success)
        }

        if (result.await()) {
            hasSyncedQuestionsForApp = true
        } else if (questionFetchRetry < 3) {
            kotlinx.coroutines.delay(30_000L)
            questionFetchRetry++
        }
    }

    var lastCachedSubjectRevision by remember(activeAppId) { mutableIntStateOf(-1) }
    var lastCachedSubjectCount by remember(activeAppId) { mutableIntStateOf(-1) }

    // Cache updated subjects from SampleData into Room off the main thread whenever modified or count changes
    LaunchedEffect(SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue, activeAppId) {
        val currentSize = SampleData.subjectsState.size
        val currentRev = SampleData.subjectUpdateRevision.intValue
        if (currentRev != lastCachedSubjectRevision || currentSize != lastCachedSubjectCount) {
            lastCachedSubjectRevision = currentRev
            lastCachedSubjectCount = currentSize
            try {
                withContext(Dispatchers.IO) {
                    val currentSubjects = SampleData.getSubjectsForApp(activeAppId)
                    if (currentSubjects.isNotEmpty()) {
                        appRepository.cacheSubjects(currentSubjects)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Failed to cache subjects", t)
            }
        }
    }

    LaunchedEffect(SampleData.questionsState.size, activeAppId) {
        val currentSize = SampleData.questionsState.size
        // Persist newly created/uploaded questions to Room even if initial DB count was 0
        if (isInitialQuestionsLoadedFromDb && currentSize > 0 && currentSize > lastSavedQuestionCount) {
            lastSavedQuestionCount = currentSize
            try {
                withContext(Dispatchers.IO) {
                    val snapshot = try { SampleData.questionsState.toList() } catch (_: Exception) { emptyList() }
                    val currentQuestions = snapshot.filter { it.appId == activeAppId || it.appId == "ALL" }
                    if (currentQuestions.isNotEmpty()) {
                        appRepository.saveQuestionsSuspend(currentQuestions)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Failed to save questions", t)
            }
        } else if (lastSavedQuestionCount < 0) {
            lastSavedQuestionCount = currentSize
        }
    }

    LaunchedEffect(currentScreen) {
        if (SampleData.hasValidSession(context)) {
            com.example.util.NavigationStateSaver.saveLastScreen(context, currentScreen)
        }
    }

    val userProfile by SampleData.userProfileState
    var wasLoggedIn by remember { mutableStateOf(userProfile.isLoggedIn) }

    fun resolveCurrentAuthenticatedUid(): String? {
        val centralUser = com.example.util.CentralIdentityAuthManager.currentUserOrNull()
        if (centralUser != null &&
            com.example.util.TenantAuthManager.isUserValidForActiveTenant(
                user = centralUser,
                appIdOverride = activeAppId,
                context = context
            )
        ) {
            return centralUser.uid
        }
        val current = firebaseAuth?.currentUser?.takeUnless { it.isAnonymous } ?: return null
        val isVerifiedAdmin = com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(context, current)
        val isValid = isVerifiedAdmin || com.example.util.TenantAuthManager.isUserValidForActiveTenant(current, activeAppId, context)
        return if (isValid) current.uid else null
    }

    var authenticatedFirebaseUid by remember {
        mutableStateOf(resolveCurrentAuthenticatedUid())
    }
    LaunchedEffect(needsAdminSessionRestore, activeAppId) {
        if (needsAdminSessionRestore) {
            val restored = com.example.util.AdminFirebaseAuthManager
                .restoreAndValidatePersistedAdminSession(context, activeAppId)
            if (restored is com.example.util.AdminAuthVerificationResult.SessionExpired ||
                restored is com.example.util.AdminAuthVerificationResult.Unauthenticated ||
                restored is com.example.util.AdminAuthVerificationResult.UnauthorizedAccount ||
                restored is com.example.util.AdminAuthVerificationResult.TenantMismatch ||
                restored is com.example.util.AdminAuthVerificationResult.ProjectMismatch
            ) {
                com.example.util.AdminSessionManager.setAdminLoggedIn(context, false)
            }
        }
    }
    LaunchedEffect(activeAppId, isAdminPortalActive) {
        val current = firebaseAuth?.currentUser?.takeUnless { it.isAnonymous }
        if (com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(context, current)) {
            authenticatedFirebaseUid = current?.uid
            android.util.Log.d(
                "MainActivity",
                "Preserving verified Single-Admin session across navigation (uid=${current?.uid}, tenant=${current?.tenantId}, activeAppId=$activeAppId)"
            )
            return@LaunchedEffect
        }
        if (!isAdminPortalActive) {
            val centralValid = centralAuth != null && com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                auth = centralAuth,
                context = context,
                appIdOverride = activeAppId
            )
            val legacyValid = firebaseAuth != null && com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                auth = firebaseAuth,
                context = context,
                appIdOverride = activeAppId
            )
            authenticatedFirebaseUid = when {
                centralValid -> centralAuth?.currentUser?.uid
                legacyValid -> firebaseAuth?.currentUser?.uid
                else -> null
            }
        }
    }
    DisposableEffect(firebaseAuth, centralAuth, activeAppId, isAdminPortalActive) {
        val authStateListener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { auth ->
            val current = auth.currentUser?.takeUnless { it.isAnonymous }
            if (com.example.util.AdminFirebaseAuthManager.isAuthFlowInProgress()) {
                // Allow active Admin Login handshake to complete and surface errors cleanly without hijacking navigation
                return@AuthStateListener
            }
            val defaultCurrent = firebaseAuth?.currentUser?.takeUnless { it.isAnonymous }
            if (com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(context, defaultCurrent)) {
                // Verified Single-Admin session stays active across Admin Panel, Home, and multi-app views until explicit logout
                authenticatedFirebaseUid = defaultCurrent?.uid
                return@AuthStateListener
            }
            if (isAdminPortalActive && SampleData.isInAdminPortalState.value) {
                // Admin portal preserves authenticated session across app switches
                return@AuthStateListener
            }
            val validForActiveTenant = com.example.util.TenantAuthManager.isUserValidForActiveTenant(
                user = current,
                appIdOverride = activeAppId,
                context = context
            )
            if (current != null && !validForActiveTenant) {
                android.util.Log.w(
                    "MainActivity",
                    "Signing out cross-tenant or invalid session (uid=${current.uid}, tenantId=${current.tenantId}) for activeAppId=$activeAppId"
                )
                try { auth.signOut() } catch (_: Exception) {}
                try {
                    com.example.util.TenantAuthManager.configureAuthForTenant(auth, activeAppId, context)
                } catch (_: Exception) {}
            }
            authenticatedFirebaseUid = resolveCurrentAuthenticatedUid()
        }
        firebaseAuth?.addAuthStateListener(authStateListener)
        centralAuth?.addAuthStateListener(authStateListener)
        onDispose {
            firebaseAuth?.removeAuthStateListener(authStateListener)
            centralAuth?.removeAuthStateListener(authStateListener)
        }
    }
    val hasLiveVerifiedAdminSession = com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(
        context,
        firebaseAuth?.currentUser?.takeUnless { it.isAnonymous }
    )
    val isAuthenticatedSession = authenticatedFirebaseUid != null || hasLiveVerifiedAdminSession
    val isPublicScreen = currentScreen is AppScreen.Login
    LaunchedEffect(authenticatedFirebaseUid, hasLiveVerifiedAdminSession, currentScreen, isAdminPortalActive) {
        val liveUid = resolveCurrentAuthenticatedUid()
        if (liveUid != null && authenticatedFirebaseUid == null) {
            authenticatedFirebaseUid = liveUid
        }
        val effectiveAuthenticated = liveUid != null || isAuthenticatedSession
        if (!effectiveAuthenticated && !isPublicScreen && !isAdminPortalActive &&
            !com.example.util.AdminFirebaseAuthManager.isAuthFlowInProgress()
        ) {
            com.example.util.NavigationStateSaver.clearLastScreen(context)
            screenHistory = emptyList()
            currentScreen = AppScreen.Login
        }
    }
    LaunchedEffect(userProfile.isLoggedIn, isAdminPortalActive) {
        if (wasLoggedIn && !userProfile.isLoggedIn && currentScreen !is AppScreen.Login && !isAdminPortalActive) {
            com.example.util.NavigationStateSaver.clearLastScreen(context)
            screenHistory = emptyList()
            currentScreen = AppScreen.Login
        }
        wasLoggedIn = userProfile.isLoggedIn
    }


    BackHandler(enabled = currentScreen != AppScreen.Home && currentScreen != AppScreen.Login) {
        goBack()
    }

    val animConfigRevision by com.example.util.AnimationConfigManager.configRevisionCounter
    val activeEngineConfig = remember(animConfigRevision, activeAppId) {
        com.example.util.AnimationConfigManager.getActiveEngineConfig(activeAppId)
    }
    val slowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor

    androidx.compose.animation.AnimatedContent(
        targetState = currentScreen,
        contentKey = { it.routeKey },
        transitionSpec = {
            com.example.ui.components.PremiumAnimationEngine.buildScreenTransition(
                masterConfig = activeEngineConfig.masterConfig,
                isForward = isNavigatingForward,
                slowMoFactor = slowMo
            )
        },
        label = "AppScreenTransition"
    ) { screen ->
        // Safety net: prevents transient white frames during drawer-close/transition races or slow first composition.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            saveableStateHolder.SaveableStateProvider(screen.routeKey) {
                when (screen) {
                is AppScreen.LanguageOnboarding -> {
                    LanguageOnboardingScreen(
                        onContinueToDashboard = {
                            com.example.util.NavigationStateSaver.saveLastScreen(context, AppScreen.Home)
                            screenHistory = emptyList()
                            currentScreen = AppScreen.Home
                        }
                    )
                }

                is AppScreen.Home -> {
                    HomeScreen(
                        reopenDrawerTrigger = reopenHomeDrawerNow,
                            onDrawerReopened = { reopenHomeDrawerNow = false },
                            onNavigateFromDrawer = { homeDrawerOpenInBackstack = true },
                            onNavigateToSubject = { subject ->
                                navigateTo(AppScreen.SyllabusExplorer(subject.id, subject))
                            },
                            onNavigateToCurrentAffairs = {
                                navigateTo(AppScreen.CurrentAffairs)
                            },
                            onNavigateToPerformance = {
                                navigateTo(AppScreen.Performance)
                            },
                            onNavigateToSubscription = {
                                navigateTo(AppScreen.Subscription)
                            },

                            onNavigateToPrivacy = {
                                navigateTo(AppScreen.LegalSupport("privacy_policy"))
                            },
                            onNavigateToPrivacySection = { section ->
                                navigateTo(AppScreen.LegalSupport(section))
                            },
                            onNavigateToHelpSupport = {
                                navigateTo(AppScreen.HelpSupport)
                            },
                            onNavigateToMockTestGenerator = {
                                navigateTo(AppScreen.MockTestGenerator)
                            },
                            onNavigateToAvailableMockTests = {
                                navigateTo(AppScreen.AvailableMockTests)
                            },
                            onNavigateToMockTests = {
                                navigateTo(AppScreen.AvailableMockTests)
                            },
                            onNavigateToDailyQuiz = {
                                navigateTo(AppScreen.AvailableMockTests)
                            },
                            onNavigateToProfile = {
                                navigateTo(AppScreen.Profile)
                            },
                            onNavigateToLogin = {
                                navigateTo(AppScreen.Login)
                            },
                            onNavigateToSavedQuestions = {
                                navigateTo(AppScreen.SavedQuestions)
                            },
                            onNavigateToAdminDashboard = {
                                navigateTo(AppScreen.AdminDashboard)
                            },
                            onNavigateToTopic = { subject, unit, topic ->
                                navigateTo(
                                    AppScreen.TopicSets(
                                        subjectId = subject.id,
                                        unitId = unit.id,
                                        topicId = topic.id,
                                        fallbackSubject = subject,
                                        fallbackUnit = unit,
                                        fallbackTopic = topic
                                    )
                                )
                            },
                            onNavigateToUnit = { subject, unit ->
                                navigateTo(
                                    AppScreen.UnitTopics(
                                        subjectId = subject.id,
                                        unitId = unit.id,
                                        fallbackSubject = subject,
                                        fallbackUnit = unit
                                    )
                                )
                            },
                            onNavigateToLeaderboard = { navigateTo(AppScreen.Leaderboard) },
                            onNavigateToFontStudio = { navigateTo(AppScreen.FontStudio) },
                            onNavigateToSettings = { navigateTo(AppScreen.Settings) },
                            onNavigateToNotifications = {
                                navigateTo(AppScreen.Notifications)
                            },
                            onNavigateToPdfViewer = { pdfUrl, pdfTitle, subjId, uId, topId, fallbackSub ->
                                val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                    SampleData.hasPremiumEntitlementForApp(activeAppId)
                                if (!allowed) {
                                    Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                    navigateTo(AppScreen.Subscription)
                                } else {
                                    navigateTo(
                                        AppScreen.PdfViewer(
                                            pdfUrl = pdfUrl,
                                            pdfTitle = pdfTitle,
                                            subjectId = subjId,
                                            unitId = uId,
                                            topicId = topId,
                                            fallbackSubject = fallbackSub
                                        )
                                    )
                                }
                            },
                            onNavigateToWebUrl = { urlDoc, label ->
                                val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                    SampleData.hasPremiumEntitlementForApp(activeAppId)
                                if (!allowed) {
                                    Toast.makeText(context, "Active Premium subscription required to open protected URL content.", Toast.LENGTH_SHORT).show()
                                    navigateTo(AppScreen.Subscription)
                                } else {
                                    navigateTo(
                                        AppScreen.WebUrlReader(
                                            urlDocId = urlDoc.id,
                                            isUniversalCa = false,
                                            fallbackUrlDoc = urlDoc,
                                            levelLabel = label
                                        )
                                    )
                                }
                            },
                            onPracticeDirectMcqs = { subject, directUnitId, title, directQuestions ->
                                val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                    SampleData.hasPremiumEntitlementForApp(subject.appId.ifBlank { activeAppId })
                                if (!allowed) {
                                    Toast.makeText(context, "Active Premium subscription required to practice MCQs.", Toast.LENGTH_SHORT).show()
                                    navigateTo(AppScreen.Subscription)
                                } else {
                                    navigateTo(
                                        AppScreen.PracticeArena(
                                            subjectId = subject.id,
                                            unitId = directUnitId,
                                            topicId = "",
                                            setName = title,
                                            setId = "direct-${subject.id}-${directUnitId.ifBlank { "subject" }}",
                                            subtopicId = "",
                                            subtopicTitle = title,
                                            preloadedQuestions = directQuestions,
                                            sectionType = PracticeSectionType.SETS_SUBTOPICS
                                        )
                                    )
                                }
                            },
                            onNavigateToAiMentor = {
                                Toast.makeText(context, "AI Mentor is available in study notes", Toast.LENGTH_SHORT).show()
                            },
                            onNavigateToVoiceLearning = { mod, subj, top ->
                                navigateTo(
                                    AppScreen.VoiceLearning(
                                        moduleName = mod.name,
                                        subjectId = subj,
                                        topicId = top
                                    )
                                )
                            },

                        )
                }

                is AppScreen.SyllabusExplorer -> {
                    SyllabusExplorerScreen(
                        subjectId = screen.subjectId,
                        fallbackSubject = screen.fallbackSubject,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onSelectUnit = { subject, unit ->
                            navigateTo(
                                AppScreen.UnitTopics(
                                    subjectId = subject.id,
                                    unitId = unit.id,
                                    fallbackSubject = subject,
                                    fallbackUnit = unit
                                )
                            )
                        },
                        onNavigateToPdfViewer = { pdfUrl, pdfTitle, subjId, uId, topId, fallbackTop ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PdfViewer(
                                        pdfUrl = pdfUrl,
                                        pdfTitle = pdfTitle,
                                        subjectId = subjId,
                                        unitId = uId,
                                        topicId = topId,
                                        fallbackSubject = screen.fallbackSubject,
                                        fallbackTopic = fallbackTop
                                    )
                                )
                            }
                        },
                        onNavigateToWebUrl = { urlDoc, label ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected URL content.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.WebUrlReader(
                                        urlDocId = urlDoc.id,
                                        isUniversalCa = false,
                                        fallbackUrlDoc = urlDoc,
                                        levelLabel = label
                                    )
                                )
                            }
                        },
                        onPracticeDirectMcqs = { subject, directUnitId, title, directQuestions ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(subject.appId.ifBlank { activeAppId })
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to practice MCQs.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = subject.id,
                                        unitId = directUnitId,
                                        topicId = "",
                                        setName = title,
                                        setId = "direct-${subject.id}-${directUnitId.ifBlank { "subject" }}",
                                        subtopicId = "",
                                        subtopicTitle = title,
                                        preloadedQuestions = directQuestions,
                                        sectionType = PracticeSectionType.SETS_SUBTOPICS
                                    )
                                )
                            }
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        },
                        onNavigateToVoiceLesson = { subjId, uId ->
                            navigateTo(
                                AppScreen.VoiceLearning(
                                    moduleName = VoiceModuleType.AUDIO_LESSONS.name,
                                    subjectId = subjId,
                                    unitId = uId
                                )
                            )
                        }
                    )
                }

                is AppScreen.UnitTopics -> {
                    UnitTopicsScreen(
                        subjectId = screen.subjectId,
                        unitId = screen.unitId,
                        fallbackSubject = screen.fallbackSubject,
                        fallbackUnit = screen.fallbackUnit,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onSelectTopic = { subject, unit, topic ->
                            navigateTo(
                                AppScreen.TopicSets(
                                    subjectId = subject.id,
                                    unitId = unit.id,
                                    topicId = topic.id,
                                    fallbackSubject = subject,
                                    fallbackUnit = unit,
                                    fallbackTopic = topic
                                )
                            )
                        },
                        onNavigateToPdfViewer = { pdfUrl, pdfTitle, subjId, uId, topId, fallbackTop ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PdfViewer(
                                        pdfUrl = pdfUrl,
                                        pdfTitle = pdfTitle,
                                        subjectId = subjId,
                                        unitId = uId,
                                        topicId = topId,
                                        fallbackSubject = screen.fallbackSubject,
                                        fallbackUnit = screen.fallbackUnit,
                                        fallbackTopic = fallbackTop
                                    )
                                )
                            }
                        },
                        onNavigateToWebUrl = { urlDoc, label ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected URL content.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.WebUrlReader(
                                        urlDocId = urlDoc.id,
                                        isUniversalCa = false,
                                        fallbackUrlDoc = urlDoc,
                                        levelLabel = label
                                    )
                                )
                            }
                        },
                        onPracticeDirectMcqs = { subject, directUnitId, title, directQuestions ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(subject.appId.ifBlank { activeAppId })
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to practice MCQs.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = subject.id,
                                        unitId = directUnitId,
                                        topicId = "",
                                        setName = title,
                                        setId = "direct-${subject.id}-${directUnitId.ifBlank { "unit" }}",
                                        subtopicId = "",
                                        subtopicTitle = title,
                                        preloadedQuestions = directQuestions,
                                        sectionType = PracticeSectionType.SETS_SUBTOPICS
                                    )
                                )
                            }
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        },
                        onNavigateToVoiceLesson = { subjId, uId ->
                            navigateTo(
                                AppScreen.VoiceLearning(
                                    moduleName = VoiceModuleType.AUDIO_LESSONS.name,
                                    subjectId = subjId,
                                    unitId = uId
                                )
                            )
                        }
                    )
                }

                is AppScreen.TopicSets -> {
                    TopicSetsScreen(
                        subjectId = screen.subjectId,
                        unitId = screen.unitId,
                        topicId = screen.topicId,
                        fallbackSubject = screen.fallbackSubject,
                        fallbackUnit = screen.fallbackUnit,
                        fallbackTopic = screen.fallbackTopic,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToPdfViewer = { pdfUrl, pdfTitle, subjId, uId, topId, fallbackTop ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PdfViewer(
                                        pdfUrl = pdfUrl,
                                        pdfTitle = pdfTitle,
                                        subjectId = subjId,
                                        unitId = uId,
                                        topicId = topId,
                                        fallbackSubject = screen.fallbackSubject,
                                        fallbackUnit = screen.fallbackUnit,
                                        fallbackTopic = fallbackTop
                                    )
                                )
                            }
                        },
                        onNavigateToWebUrl = { urlDoc, label ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected URL content.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.WebUrlReader(
                                        urlDocId = urlDoc.id,
                                        isUniversalCa = false,
                                        fallbackUrlDoc = urlDoc,
                                        levelLabel = label
                                    )
                                )
                            }
                        },
                        onNavigateToVoiceLesson = { subjId, topId ->
                            navigateTo(
                                AppScreen.VoiceLearning(
                                    moduleName = VoiceModuleType.AUDIO_LESSONS.name,
                                    subjectId = subjId,
                                    unitId = screen.unitId,
                                    topicId = topId
                                )
                            )
                        },
                        onSelectSet = { practiceSet, _ ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to access this practice set.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = screen.subjectId,
                                        unitId = screen.unitId,
                                        topicId = screen.topicId,
                                        setName = practiceSet.title,
                                        setId = practiceSet.id,
                                        subtopicId = "",
                                        subtopicTitle = "",
                                        preloadedQuestions = practiceSet.questions,
                                        sectionType = PracticeSectionType.SETS_SUBTOPICS
                                    )
                                )
                            }
                        },
                        onSelectSubtopic = { subtopicPracticeSet, subtopicTitle ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to access this subtopic.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = screen.subjectId,
                                        unitId = screen.unitId,
                                        topicId = screen.topicId,
                                        setName = subtopicTitle,
                                        setId = "",
                                        subtopicId = subtopicPracticeSet.id,
                                        subtopicTitle = subtopicTitle,
                                        preloadedQuestions = subtopicPracticeSet.questions,
                                        sectionType = PracticeSectionType.SETS_SUBTOPICS
                                    )
                                )
                            }
                        },
                        testResults = allTestResults,
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        },
                    )
                }

                is AppScreen.SetSubtopics -> {
                    SetSubtopicsScreen(
                        subjectId = screen.subjectId,
                        unitId = screen.unitId,
                        topicId = screen.topicId,
                        setId = screen.setId,
                        setNumber = screen.setNumber,
                        setTitle = screen.setTitle,
                        fallbackSubject = screen.fallbackSubject,
                        fallbackUnit = screen.fallbackUnit,
                        fallbackTopic = screen.fallbackTopic,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onSelectSubtopic = { subtopicPracticeSet, subtopicTitle ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to access this subtopic.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = screen.subjectId,
                                        unitId = screen.unitId,
                                        topicId = screen.topicId,
                                        setName = subtopicTitle,
                                        setId = screen.setId,
                                        subtopicId = subtopicPracticeSet.id,
                                        subtopicTitle = subtopicTitle,
                                        preloadedQuestions = subtopicPracticeSet.questions,
                                        sectionType = PracticeSectionType.SETS_SUBTOPICS
                                    )
                                )
                            }
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        }
                    )
                }





                is AppScreen.PracticeArena -> {
                    val resolvedSectionType = screen.sectionType ?: when {
                        screen.subjectId == "subj-current-affairs" -> PracticeSectionType.CURRENT_AFFAIRS
                        screen.subjectId.contains("mock", ignoreCase = true) -> PracticeSectionType.MOCK_TESTS
                        screen.subjectId.contains("bookmark", ignoreCase = true) || screen.subjectId.equals("saved", ignoreCase = true) -> PracticeSectionType.BOOKMARKS
                        else -> PracticeSectionType.SETS_SUBTOPICS
                    }

                    val requiresPremiumForSession = resolvedSectionType == PracticeSectionType.SETS_SUBTOPICS &&
                        screen.subjectId != "subj-current-affairs" &&
                        !screen.subjectId.equals("saved", ignoreCase = true) &&
                        !screen.subjectId.contains("bookmark", ignoreCase = true)
                    val isEntitledForSession = !requiresPremiumForSession ||
                        com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                        SampleData.hasPremiumEntitlementForApp(activeAppId)
                    if (!isEntitledForSession) {
                        androidx.compose.runtime.LaunchedEffect(screen.setId, screen.subtopicId, activeAppId) {
                            Toast.makeText(context, "Active Premium subscription required to access questions and explanations.", Toast.LENGTH_SHORT).show()
                            goBack()
                            navigateTo(AppScreen.Subscription)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("practice_arena_premium_gate"),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    } else {

                    val questions = remember(
                        screen.subjectId,
                        screen.unitId,
                        screen.topicId,
                        screen.setName,
                        screen.subtopicTitle,
                        screen.preloadedQuestions
                    ) {
                        if (screen.preloadedQuestions.isNotEmpty()) {
                            screen.preloadedQuestions
                        } else {
                            val resolvedSetName = screen.subtopicTitle.ifBlank { screen.setName }
                            com.example.util.OfflineSyncManager.getQuestionsForPractice(
                                context = context,
                                subjectId = screen.subjectId,
                                unitId = screen.unitId,
                                topicId = screen.topicId,
                                setName = resolvedSetName
                            )
                        }
                    }
                    val sessionKey = screen.subtopicId.ifBlank {
                        screen.setId.ifBlank {
                            screen.topicId.takeIf { screen.subjectId == "subj-current-affairs" } ?: "session-${screen.setName}"
                        }
                    }
                    PracticeArenaScreen(
                        practiceSessionId = sessionKey,
                        questions = questions,
                        title = screen.subtopicTitle.ifBlank { screen.setName },
                        sectionType = resolvedSectionType,
                        isMockTest = resolvedSectionType == PracticeSectionType.MOCK_TESTS,
                        initialQuestionIndex = screen.initialQuestionIndex,
                        preserveQuestionOrder = screen.preserveQuestionOrder,
                        initialBookmarkedIds = bookmarkedQuestions.map { it.id }.toSet(),
                        onToggleBookmark = { q -> appRepository.toggleBookmark(q) },
                        onAskAiVoiceTutor = { q ->
                            Toast.makeText(context, "AI Tutor is not available", Toast.LENGTH_SHORT).show()
                        },
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onSubmitTest = { correctCount, wrongCount, scoreVal, userAnsMap, elapsedSec ->
                            val practiceTitle = screen.subtopicTitle.ifBlank { screen.setName }
                            val totalQs = questions.size.coerceAtLeast(1)
                            val attemptedQs = (correctCount + wrongCount).coerceAtLeast(1)
                            val unanswered = (totalQs - (correctCount + wrongCount)).coerceAtLeast(0)
                            val pctFloat = ((correctCount.toFloat() / totalQs.toFloat()) * 100f).coerceIn(0f, 100f)
                            val accPct = if (correctCount + wrongCount > 0) ((correctCount * 100) / attemptedQs) else 0
                            val dateFormatted = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
                            val newResult = com.example.model.TestResult(
                                id = UUID.randomUUID().toString(),
                                testName = practiceTitle,
                                totalQuestions = totalQs,
                                score = correctCount,
                                percentage = pctFloat.toInt(),
                                accuracy = "$accPct%",
                                date = dateFormatted,
                                appId = activeAppId,
                                testType = if (screen.subjectId == "subj-current-affairs") {
                                    "CURRENT_AFFAIRS"
                                } else {
                                    "PRACTICE_SET"
                                }
                            )
                            SampleData.testResultsState.add(0, newResult)
                            appRepository.saveTestResult(
                                testTitle = practiceTitle,
                                totalQuestions = totalQs,
                                correctCount = correctCount,
                                wrongCount = wrongCount,
                                unansweredCount = unanswered,
                                percentage = pctFloat,
                                accuracyStr = "$accPct%",
                                timeSeconds = elapsedSec,
                                userAnswers = userAnsMap,
                                testType = if (screen.subjectId == "subj-current-affairs") {
                                    "CURRENT_AFFAIRS"
                                } else {
                                    "PRACTICE_SET"
                                }
                            )
                            coroutineScope.launch {
                                try {
                                    val completedTopic = screen.topicId.takeIf { it.isNotBlank() && it != "saved" }
                                    if (completedTopic != null) {
                                        appRepository.userProgressRepository.completeTopic(activeAppId, completedTopic)
                                    }
                                    leaderboardRepository.processVerifiedTestResult(
                                        testId = sessionKey,
                                        testTitle = practiceTitle,
                                        totalQuestions = totalQs,
                                        correctAnswers = correctCount,
                                        percentage = pctFloat,
                                        timeSeconds = elapsedSec,
                                        subjectId = screen.subjectId
                                    )
                                } catch (_: Exception) {}
                            }
                            navigateTo(
                                AppScreen.Result(
                                    subjectId = screen.subjectId,
                                    unitId = screen.unitId,
                                    topicId = screen.topicId,
                                    setName = screen.setName,
                                    setId = screen.setId,
                                    subtopicId = screen.subtopicId,
                                    subtopicTitle = screen.subtopicTitle,
                                    questions = questions,
                                    userAnswers = userAnsMap,
                                    correctCount = correctCount,
                                    wrongCount = wrongCount,
                                    score = scoreVal,
                                    timeSpent = elapsedSec.toLong()
                                )
                            )
                        }
                    )
                    }
                }

                is AppScreen.Result -> {
                    val resultQuestions = screen.questions.ifEmpty { SampleData.questionsState.take(10) }

                    // Resolve next set or next subtopic navigation
                    val (hasNextItem, nextTitle, nextNavAction) = resolveNextNavigation(
                        screen = screen,
                        navigateToPractice = { nSub, nUnit, nTopic, nSetTitle, nSetId, nSubId, nSubTitle, nQs ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to access this practice set.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = nSub,
                                        unitId = nUnit,
                                        topicId = nTopic,
                                        setName = nSetTitle,
                                        setId = nSetId,
                                        subtopicId = nSubId,
                                        subtopicTitle = nSubTitle,
                                        preloadedQuestions = nQs
                                    )
                                )
                            }
                        }
                    )

                    ResultScreen(
                        questions = resultQuestions,
                        userAnswers = screen.userAnswers,
                        correctCount = screen.correctCount,
                        wrongCount = screen.wrongCount,
                        score = screen.score,
                        timeSpentSeconds = screen.timeSpent,
                        initialBookmarkedIds = bookmarkedQuestions.map { it.id }.toSet(),
                        onToggleBookmark = { q -> appRepository.toggleBookmark(q) },
                        onPracticeAgain = {
                            navigateTo(
                                AppScreen.PracticeArena(
                                    subjectId = screen.subjectId,
                                    unitId = screen.unitId,
                                    topicId = screen.topicId,
                                    setName = screen.setName,
                                    setId = screen.setId,
                                    subtopicId = screen.subtopicId,
                                    subtopicTitle = screen.subtopicTitle,
                                    preloadedQuestions = resultQuestions
                                )
                            )
                        },
                        onBackToPrevious = { goBack() },
                        onBackToHome = { navigateToHome() },
                        onNextSet = nextNavAction,
                        nextItemTitle = nextTitle,
                        isSubtopicPractice = screen.subtopicTitle.isNotBlank(),
                        hasNextItem = hasNextItem,
                        isCurrentAffairs = screen.subjectId == "subj-current-affairs"
                    )
                }


                is AppScreen.Subscription -> {
                    SubscriptionScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToPayment = { planId, isOneDayPass ->
                            navigateTo(AppScreen.PaymentGateway(planId, isOneDayPass))
                        }
                    )
                }

                is AppScreen.PaymentGateway -> {
                    PaymentGatewayScreen(
                        planId = screen.planId,
                        isOneDayPass = screen.isOneDayPass,
                        onBack = { goBack() },
                        onSuccess = { navigateToHome() }
                    )
                }

                is AppScreen.Login -> {
                    LoginScreen(
                        onBack = {
                            if (SampleData.hasValidSession(context)) {
                                goBack()
                            } else {
                                (context as? android.app.Activity)?.finish()
                            }
                        },
                        onLoginSuccess = {
                            authenticatedFirebaseUid = resolveCurrentAuthenticatedUid()
                            com.example.util.NavigationStateSaver.saveLastScreen(context, AppScreen.Home)
                            screenHistory = emptyList()
                            currentScreen = AppScreen.Home
                        },
                        onNavigateToAdminDashboard = {
                            navigateTo(AppScreen.AdminDashboard)
                        }
                    )
                }

                is AppScreen.AdminDashboard -> {
                    val hasActiveAdmin = (adminSessionVersion >= 0) &&
                        com.example.util.AdminSessionManager.isAdminLoggedIn(context)
                    if (!hasActiveAdmin) {
                        AdminLoginDialog(
                            onDismiss = {
                                if (SampleData.hasValidSession(context)) {
                                    navigateToHome()
                                } else {
                                    com.example.util.NavigationStateSaver.clearLastScreen(context)
                                    screenHistory = emptyList()
                                    currentScreen = AppScreen.Login
                                }
                            },
                            onLoginSuccess = {
                                authenticatedFirebaseUid = firebaseAuth?.currentUser?.uid
                            }
                        )
                    } else {
                        AdminDashboardScreen(
                            onSwitchToUserPage = {
                                val liveAdmin = firebaseAuth?.currentUser?.takeUnless { it.isAnonymous }
                                if (liveAdmin != null) {
                                    authenticatedFirebaseUid = liveAdmin.uid
                                }
                                if (com.example.util.AdminSessionManager.isAdminLoggedIn(context)) {
                                    SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
                                        role = com.example.model.UserRole.ADMIN,
                                        isLoggedIn = true
                                    )
                                }
                                SampleData.isInAdminPortalState.value = false
                                navigateToHome()
                            },
                            onLogout = {
                                authenticatedFirebaseUid = null
                                com.example.util.NavigationStateSaver.clearLastScreen(context)
                                screenHistory = emptyList()
                                currentScreen = AppScreen.Login
                            },
                            onLogoutToHome = {
                                authenticatedFirebaseUid = firebaseAuth?.currentUser?.uid
                                if (authenticatedFirebaseUid != null) {
                                    navigateToHome()
                                } else {
                                    com.example.util.NavigationStateSaver.clearLastScreen(context)
                                    screenHistory = emptyList()
                                    currentScreen = AppScreen.Login
                                }
                            },
                            onLogoutToLogin = {
                                authenticatedFirebaseUid = null
                                com.example.util.NavigationStateSaver.clearLastScreen(context)
                                screenHistory = emptyList()
                                currentScreen = AppScreen.Login
                            },
                            onNavigateToSubscription = { navigateTo(AppScreen.Subscription) }
                        )
                    }
                }

                is AppScreen.Profile -> {
                    UserProfileScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToSubscription = { navigateTo(AppScreen.Subscription) },
                        onNavigateToLogin = {
                            authenticatedFirebaseUid = null
                            com.example.util.NavigationStateSaver.clearLastScreen(context)
                            screenHistory = emptyList()
                            currentScreen = AppScreen.Login
                        },
                        onNavigateToSavedQuestions = { navigateTo(AppScreen.SavedQuestions) },
                        onNavigateToContact = { navigateTo(AppScreen.HelpSupport) },
                        onNavigateToPrivacy = { navigateTo(AppScreen.LegalSupport("privacy_policy")) },
                        onNavigateToPerformance = { navigateTo(AppScreen.Performance) },
                        onNavigateToSubject = { subject ->
                            navigateTo(AppScreen.SyllabusExplorer(subject))
                        },
                        onNavigateToTopic = { subject, unit, topic ->
                            navigateTo(AppScreen.TopicSets(subject, unit, topic))
                        },
                        onNavigateToMockTests = { navigateTo(AppScreen.AvailableMockTests) }
                    )
                }

                is AppScreen.ContactUs -> {
                    ContactUsScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToFaq = { navigateTo(AppScreen.HelpSupport) },
                        onNavigateToHelpCenter = { navigateTo(AppScreen.HelpSupport) }
                    )
                }

                is AppScreen.HelpSupport -> {
                    HelpSupportScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }


                is AppScreen.LegalSupport -> {
                    LegalSupportCenterScreen(
                        initialSection = screen.initialSection,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }

                is AppScreen.SavedQuestions -> {
                    SavedQuestionsScreen(
                        savedQuestions = bookmarkedQuestions,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onRemoveBookmark = { qId -> appRepository.removeBookmark(qId) },
                        onPracticeSaved = { savedQs, practiceTitle, initialIndex ->
                            if (savedQs.isNotEmpty()) {
                                val targetIndex = initialIndex.coerceIn(0, savedQs.size - 1)
                                val targetQuestionId = savedQs.getOrNull(targetIndex)?.id ?: "0"
                                navigateTo(
                                    AppScreen.PracticeArena(
                                        subjectId = "saved",
                                        unitId = "saved",
                                        topicId = "saved",
                                        setName = practiceTitle,
                                        setId = "saved_${practiceTitle.hashCode()}_${savedQs.size}_$targetQuestionId",
                                        preloadedQuestions = savedQs,
                                        initialQuestionIndex = targetIndex,
                                        preserveQuestionOrder = true,
                                        sectionType = PracticeSectionType.BOOKMARKS
                                    )
                                )
                            }
                        },
                        onNavigateToExplore = { navigateToHome() }
                    )
                }

                is AppScreen.Notifications -> {
                    NotificationsScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToDeepLink = { target ->
                            val normalized = target.trim().lowercase()
                            when {
                                normalized.contains("subscri") || normalized.contains("pro") || normalized.contains("plan") ->
                                    navigateTo(AppScreen.Subscription)
                                normalized.contains("mock") ->
                                    navigateTo(AppScreen.AvailableMockTests)
                                normalized.contains("affair") || normalized.contains("ca") ->
                                    navigateTo(AppScreen.CurrentAffairs)
                                normalized.contains("saved") || normalized.contains("bookmark") ->
                                    navigateTo(AppScreen.SavedQuestions)
                                normalized.contains("leader") ->
                                    navigateTo(AppScreen.Leaderboard)
                                normalized.contains("perform") ->
                                    navigateTo(AppScreen.Performance)
                                else -> navigateToHome()
                            }
                        }
                    )
                }

                is AppScreen.CurrentAffairs -> {
                    CurrentAffairsScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToPractice = { subId, unitId, topicId, setName ->
                            navigateTo(
                                AppScreen.PracticeArena(
                                    subjectId = subId,
                                    unitId = unitId,
                                    topicId = topicId,
                                    setName = setName,
                                    setId = topicId,
                                    sectionType = PracticeSectionType.CURRENT_AFFAIRS
                                )
                            )
                        },
                        onNavigateToSubscription = { navigateTo(AppScreen.Subscription) },
                        onNavigateToPdf = { pdfUrl, title ->
                            navigateTo(
                                AppScreen.PdfViewer(
                                    pdfUrl = pdfUrl,
                                    pdfTitle = title
                                )
                            )
                        }
                    )
                }

                is AppScreen.MockTestGenerator -> {
                    MockTestGeneratorScreen(
                        onNavigateBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onTestGenerated = { newTest ->
                            if (SampleData.generatedMockTestsState.none { it.id == newTest.id }) {
                                SampleData.generatedMockTestsState.add(0, newTest)
                            }
                            appRepository.saveMockTest(newTest)
                        },
                        pastTests = SampleData.generatedMockTestsState,
                        onStartGeneratedTest = { test ->
                            if (SampleData.generatedMockTestsState.none { it.id == test.id }) {
                                SampleData.generatedMockTestsState.add(0, test)
                            }
                            appRepository.saveMockTest(test)
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onNavigateToAvailableTests = {
                            navigateTo(AppScreen.AvailableMockTests)
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        }
                    )
                }

                is AppScreen.AvailableMockTests -> {
                    AvailableMockTestsScreen(
                        onNavigateBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToGenerator = {
                            navigateTo(AppScreen.MockTestGenerator)
                        },
                        onStartTest = { test ->
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onResumeTest = { test ->
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onReattemptTest = { test ->
                            val reattemptTest = test.copy(
                                status = "Not Started",
                                userAnswers = emptyMap(),
                                score = null,
                                correctAnswers = 0,
                                wrongAnswers = 0,
                                unanswered = test.questions.size,
                                timeTakenSeconds = 0,
                                remainingSeconds = test.durationMinutes * 60,
                                currentIndex = 0,
                                markedForReview = emptySet(),
                                skippedQuestions = emptySet(),
                                percentage = null
                            )
                            val index = SampleData.generatedMockTestsState.indexOfFirst { it.id == test.id }
                            if (index != -1) {
                                SampleData.generatedMockTestsState[index] = reattemptTest
                            }
                            appRepository.saveMockTest(reattemptTest)
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = reattemptTest.id,
                                    testTitle = reattemptTest.title,
                                    timeMinutes = reattemptTest.durationMinutes
                                )
                            )
                        },
                        onGenerateFreshTest = { test ->
                            val allQuestions = SampleData.questionsState.filter {
                                it.isActive &&
                                    (it.appId == test.appId || it.appId == "ALL" || it.subjectId == "subj-current-affairs")
                            }
                            try {
                                val freshTest = com.example.util.MockTestEngine.generateTest(
                                    appId = test.appId,
                                    title = test.title,
                                    examType = test.examType,
                                    testMode = test.testMode,
                                    configs = test.subjectConfigs,
                                    totalQuestions = test.totalQuestions,
                                    positiveMarks = test.positiveMarks,
                                    negativeMarks = test.negativeMarks,
                                    durationMinutes = test.durationMinutes,
                                    totalMarks = test.totalMarks,
                                    difficulty = test.difficulty,
                                    selectionMode = test.selectionMode,
                                    selectedSubjectNames = test.selectedSubjectNames,
                                    selectedUnitNames = test.selectedUnitNames,
                                    selectedTopicNames = test.selectedTopicNames,
                                    selectedCurrentAffairsMonths = test.selectedCurrentAffairsMonths,
                                    availableQuestionPoolCount = test.availableQuestionPoolCount,
                                    examMode = test.examMode,
                                    randomizeQuestionOrder = test.questionOrderRandomized,
                                    randomizeAnswerOptions = test.answerOptionRandomized,
                                    allQuestions = allQuestions,
                                    pastTests = SampleData.generatedMockTestsState,
                                    customSections = test.customSections,
                                    monthlyCurrentAffairs = SampleData.getMonthlyCurrentAffairs(),
                                    excludePreviouslyUsedQuestions = true,
                                    allowPreviouslyUsedQuestions = false,
                                    paperVersion = test.paperVersion + 1,
                                    configurationId = test.configurationId
                                )
                                SampleData.generatedMockTestsState.add(0, freshTest)
                                appRepository.saveMockTest(freshTest)
                                navigateTo(
                                    AppScreen.FullLengthMockTest(
                                        testId = freshTest.id,
                                        testTitle = freshTest.title,
                                        timeMinutes = freshTest.durationMinutes
                                    )
                                )
                            } catch (e: IllegalArgumentException) {
                                android.widget.Toast.makeText(
                                    context,
                                    e.message ?: "Insufficient unused questions for a fresh paper.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onViewResult = { test ->
                            navigateTo(AppScreen.MockTestResult(test.id))
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        }
                    )
                }

                is AppScreen.FullLengthMockTest -> {
                    val activeTest = SampleData.generatedMockTestsState.find { it.id == screen.testId }
                    if (activeTest != null) {
                        val oldestAppTestId = SampleData.generatedMockTestsState
                            .filter { it.appId == activeTest.appId || it.appId.isBlank() }
                            .minByOrNull { it.createdAt }?.id
                        FullLengthMockTestScreen(
                            test = activeTest,
                            isFree = activeTest.id == oldestAppTestId,
                            initialBookmarkedIds = bookmarkedQuestions.map { it.id }.toSet(),
                            onToggleBookmark = { q -> appRepository.toggleBookmark(q) },
                            onBack = { goBack() },
                            onSubmitTest = { correct, wrong, score, userAnswers, timeTakenSeconds ->
                                val totalQs = activeTest.questions.size
                                val unanswered = (totalQs - (correct + wrong)).coerceAtLeast(0)
                                val totalMarks = if (activeTest.totalMarks > 0) activeTest.totalMarks else (totalQs * activeTest.positiveMarks).coerceAtLeast(1.0)
                                val attempted = correct + wrong
                                val percentage = if (totalMarks > 0) (score / totalMarks * 100.0).coerceIn(0.0, 100.0) else 0.0
                                val accuracy = if (attempted > 0) "${(correct.toDouble() / attempted * 100).toInt()}%" else "0%"
                                val newRecord = MockTestAttemptRecord(
                                    attemptId = UUID.randomUUID().toString(),
                                    attemptNumber = activeTest.attemptsHistory.size + 1,
                                    completedAt = System.currentTimeMillis(),
                                    score = score,
                                    totalMarks = totalMarks,
                                    correctAnswers = correct,
                                    wrongAnswers = wrong,
                                    unanswered = unanswered,
                                    timeTakenSeconds = timeTakenSeconds,
                                    percentage = percentage,
                                    accuracyStr = accuracy,
                                    userAnswers = userAnswers
                                )
                                val updatedHistory = activeTest.attemptsHistory + newRecord
                                val updatedTest = activeTest.copy(
                                    status = "Completed",
                                    score = score,
                                    correctAnswers = correct,
                                    wrongAnswers = wrong,
                                    unanswered = unanswered,
                                    userAnswers = userAnswers,
                                    timeTakenSeconds = timeTakenSeconds,
                                    attemptsHistory = updatedHistory
                                )
                                val idx = SampleData.generatedMockTestsState.indexOfFirst { it.id == activeTest.id }
                                if (idx != -1) {
                                    SampleData.generatedMockTestsState[idx] = updatedTest
                                }
                                appRepository.saveMockTest(updatedTest)
                                val attemptedQs = (correct + wrong).coerceAtLeast(1)
                                val accPct = if (correct + wrong > 0) ((correct * 100) / attemptedQs) else 0
                                val dateFormatted = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(newRecord.completedAt))
                                val testResult = com.example.model.TestResult(
                                    id = newRecord.attemptId,
                                    testName = activeTest.title,
                                    totalQuestions = totalQs,
                                    score = correct,
                                    percentage = percentage.toInt(),
                                    accuracy = "$accPct%",
                                    date = dateFormatted,
                                    appId = activeTest.appId,
                                    testType = activeTest.testMode.name
                                )
                                SampleData.testResultsState.add(0, testResult)
                                appRepository.saveTestResult(
                                    testTitle = activeTest.title,
                                    totalQuestions = totalQs,
                                    correctCount = correct,
                                    wrongCount = wrong,
                                    unansweredCount = unanswered,
                                    percentage = percentage.toFloat(),
                                    accuracyStr = "$accPct%",
                                    timeSeconds = timeTakenSeconds,
                                    userAnswers = userAnswers,
                                    testType = activeTest.testMode.name
                                )
                                coroutineScope.launch {
                                    try {
                                        leaderboardRepository.processVerifiedTestResult(
                                            testId = activeTest.id,
                                            testTitle = activeTest.title,
                                            totalQuestions = totalQs,
                                            correctAnswers = correct,
                                            percentage = percentage.toFloat(),
                                            timeSeconds = timeTakenSeconds
                                        )
                                    } catch (_: Exception) {}
                                }
                                navigateTo(AppScreen.MockTestResult(activeTest.id))
                            },
                            onPauseTest = { currentIndex, remainingSeconds, elapsedSeconds, markedForReview, skippedQuestionIds, userAnswers ->
                                val updatedTest = activeTest.withPausedProgress(
                                    currentIndex = currentIndex,
                                    remainingSeconds = remainingSeconds,
                                    timeTakenSeconds = elapsedSeconds,
                                    markedForReview = markedForReview,
                                    skippedQuestions = skippedQuestionIds,
                                    userAnswers = userAnswers
                                ).copy(
                                    status = if (userAnswers.isNotEmpty()) "In Progress" else activeTest.status
                                )
                                val idx = SampleData.generatedMockTestsState.indexOfFirst { it.id == activeTest.id }
                                if (idx != -1) {
                                    SampleData.generatedMockTestsState[idx] = updatedTest
                                }
                                appRepository.saveMockTest(updatedTest)
                                goBack()
                            },
                            onNavigateToSubscription = {
                                navigateTo(AppScreen.Subscription)
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            goBack()
                        }
                    }
                }

                is AppScreen.MockTestResult -> {
                    val resultTest = SampleData.generatedMockTestsState.find { it.id == screen.testId }
                    if (resultTest != null) {
                        MockTestResultScreen(
                            test = resultTest,
                            onBack = { goBack() },
                            onNavigateToHome = { navigateToHome() }
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            goBack()
                        }
                    }
                }

                is AppScreen.MockTests -> {
                    AvailableMockTestsScreen(
                        onNavigateBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToGenerator = {
                            navigateTo(AppScreen.MockTestGenerator)
                        },
                        onStartTest = { test ->
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onResumeTest = { test ->
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onReattemptTest = { test ->
                            navigateTo(
                                AppScreen.FullLengthMockTest(
                                    testId = test.id,
                                    testTitle = test.title,
                                    timeMinutes = test.durationMinutes
                                )
                            )
                        },
                        onViewResult = { test ->
                            navigateTo(AppScreen.MockTestResult(test.id))
                        },
                        onNavigateToSubscription = {
                            navigateTo(AppScreen.Subscription)
                        }
                    )
                }

                is AppScreen.Performance -> {
                    PerformanceBoardScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToSubject = { subject ->
                            navigateTo(AppScreen.SyllabusExplorer(subject))
                        },
                        onNavigateToTopic = { subject, unit, topic ->
                            navigateTo(AppScreen.TopicSets(subject, unit, topic))
                        },
                        onNavigateToMockTests = {
                            navigateTo(AppScreen.AvailableMockTests)
                        }
                    )
                }

                is AppScreen.Leaderboard -> {
                    LeaderboardScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }

                is AppScreen.FontStudio -> {
                    UnicodeFontStudioScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }

                is AppScreen.Settings -> {
                    SettingsScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToAnimationStudio = { navigateTo(AppScreen.AnimationStudio) },
                        onNavigateToCardDesignStudio = { navigateTo(AppScreen.CardDesignStudio) }
                    )
                }

                is AppScreen.AnimationStudio -> {
                    AnimationStudioScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }

                is AppScreen.CardDesignStudio -> {
                    CardDesignStudioScreen(
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() }
                    )
                }

                is AppScreen.PdfViewer -> {
                    PdfViewerScreen(
                        pdfUrl = screen.pdfUrl,
                        pdfTitle = screen.pdfTitle,
                        subjectId = screen.subjectId,
                        unitId = screen.unitId,
                        topicId = screen.topicId,
                        fallbackSubject = screen.fallbackSubject,
                        fallbackUnit = screen.fallbackUnit,
                        fallbackTopic = screen.fallbackTopic,
                        onNavigateBack = { goBack() },
                        onNavigateHome = { navigateToHome() },
                        onNavigateToSubscription = { navigateTo(AppScreen.Subscription) },
                        onNavigateToTopicPdf = { nSubj, nUnit, nTopic, nTitle, nPdfUrl, nTopicModel ->
                            val allowed = com.example.util.AdminSessionManager.isAdminLoggedIn(context) ||
                                SampleData.hasPremiumEntitlementForApp(activeAppId)
                            if (!allowed) {
                                Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                navigateTo(AppScreen.Subscription)
                            } else {
                                navigateTo(
                                    AppScreen.PdfViewer(
                                        pdfUrl = nPdfUrl,
                                        pdfTitle = nTitle,
                                        subjectId = nSubj,
                                        unitId = nUnit,
                                        topicId = nTopic,
                                        fallbackSubject = screen.fallbackSubject,
                                        fallbackUnit = screen.fallbackUnit,
                                        fallbackTopic = nTopicModel
                                    )
                                )
                            }
                        }
                    )
                }

                is AppScreen.WebUrlReader -> {
                    WebUrlArticleReaderScreen(
                        urlDocId = screen.urlDocId,
                        isUniversalCa = screen.isUniversalCa,
                        fallbackUrlDoc = screen.fallbackUrlDoc,
                        levelLabel = screen.levelLabel,
                        onBack = { goBack() },
                        onHome = { navigateToHome() },
                        onNavigateToSubscription = { navigateTo(AppScreen.Subscription) }
                    )
                }

                is AppScreen.VoiceLearning -> {
                    val resolvedModule = remember(screen.moduleName) {
                        VoiceModuleType.entries.firstOrNull {
                            it.name.equals(screen.moduleName, ignoreCase = true)
                        } ?: VoiceModuleType.AUDIO_LESSONS
                    }
                    VoiceLearningScreen(
                        initialModule = resolvedModule,
                        initialSubjectId = screen.subjectId,
                        initialUnitId = screen.unitId,
                        initialTopicId = screen.topicId,
                        onBack = { goBack() },
                        onNavigateToHome = { navigateToHome() },
                        onNavigateToSubscription = { navigateTo(AppScreen.Subscription) }
                    )
                }

            }
        }
        }
    }
}

@Composable
private fun SafeNavigationLoadingScreen() {
    val loadingSpec = com.example.util.AnimationConfigManager.resolveSpec(
        com.example.model.AnimatableTarget.LOADING_STATES
    )
    val slowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor
    val pulseScale = if (loadingSpec.enabled &&
        loadingSpec.loadingAnimationType != com.example.model.LoadingStateAnimationType.NONE
    ) {
        val dur = ((loadingSpec.durationMs.coerceIn(300, 2000)) / slowMo.coerceIn(0.15f, 2f))
            .toInt()
            .coerceIn(220, 3000)
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "safeNavLoading")
        val animVal by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(
                    durationMillis = dur,
                    easing = com.example.ui.components.PremiumAnimationEngine.resolveEasing(loadingSpec.easingCurve)
                ),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "safeNavPulse"
        )
        animVal
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        PremiumRainbowLoader(
            size = RainbowLoaderSize.LARGE,
            contentDesc = "Loading screen",
            testTag = "safe_navigation_loading_spinner",
            modifier = Modifier.graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
        )
    }
}

private fun resolveNextNavigation(
    screen: AppScreen.Result,
    navigateToPractice: (String, String, String, String, String, String, String, List<Question>) -> Unit
): Triple<Boolean, String?, (() -> Unit)?> {
    val activeAppId = SampleData.currentActiveAppId.value
    val input = com.example.util.PracticeNextNavigationInput(
        subjectId = screen.subjectId,
        unitId = screen.unitId,
        topicId = screen.topicId,
        setName = screen.setName,
        setId = screen.setId,
        subtopicId = screen.subtopicId,
        subtopicTitle = screen.subtopicTitle,
        currentQuestions = screen.questions
    )
    var resolved = com.example.util.PracticeNextNavigationResolver.resolveFromSampleData(
        input = input,
        activeAppId = activeAppId
    )
    if (!resolved.hasNextItem && screen.subtopicTitle.isBlank() && screen.subtopicId.isBlank()) {
        val fallbackSets = SampleData.getSetsForHierarchyLevel(
            screen.subjectId,
            screen.unitId,
            screen.topicId,
            activeAppId
        )
        if (fallbackSets.isNotEmpty()) {
            resolved = com.example.util.PracticeNextNavigationResolver.resolve(
                input = input,
                activeAppId = activeAppId,
                subjects = SampleData.getSubjectsForApp(activeAppId),
                allQuestions = emptyList(),
                fallbackSets = fallbackSets
            )
        }
    }
    if (!resolved.hasNextItem || resolved.questions.isEmpty()) {
        return Triple(false, null, null)
    }
    val action: () -> Unit = {
        navigateToPractice(
            resolved.subjectId,
            resolved.unitId,
            resolved.topicId,
            resolved.setName,
            resolved.setId,
            resolved.subtopicId,
            resolved.subtopicTitle,
            resolved.questions
        )
    }
    return Triple(true, resolved.nextButtonTitle, action)
}
