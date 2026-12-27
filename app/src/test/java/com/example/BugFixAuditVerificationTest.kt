package com.example

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.Question
import com.example.model.UserRole
import com.example.repository.AppRepository
import com.example.db.toEntity
import com.example.ui.components.SubjectCardDesignTokens
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.viewmodel.SyllabusUiState
import com.example.viewmodel.SyllabusViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class BugFixAuditVerificationTest {

    private lateinit var context: Context
    private lateinit var originalSubjects: List<Subject>
    private lateinit var originalQuestions: List<Question>
    private lateinit var originalActiveAppId: String

    @Test
    fun `home Practice Arena shortcut does not contain a coming-soon placeholder`() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java/com/example/ui/screens/HomeScreen.kt").exists() }
            ?: error("Could not locate project root")
        val homeScreen = File(
            projectRoot,
            "app/src/main/java/com/example/ui/screens/HomeScreen.kt"
        ).readText()
        assertFalse(homeScreen.contains("Practice Arena feature coming soon"))
        assertTrue(homeScreen.contains("onPracticeDirectMcqs"))
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        originalSubjects = SampleData.subjectsState.toList()
        originalQuestions = SampleData.questionsState.toList()
        originalActiveAppId = SampleData.currentActiveAppId.value
        AdminSessionManager.logout(context)
        SampleData.isInAdminPortalState.value = false
    }

    @After
    fun tearDown() {
        SampleData.isInAdminPortalState.value = false
        AdminSessionManager.logout(context)
        SampleData.subjectsState.clear()
        SampleData.subjectsState.addAll(originalSubjects)
        SampleData.questionsState.clear()
        SampleData.questionsState.addAll(originalQuestions)
        SampleData.invalidateQuestionIndex()
        SampleData.setActiveApp(originalActiveAppId, preserveAdminSession = false)
    }

    @Test
    fun `card design tokens enforce identical geometry across Subject, Unit, and Topic cards`() {
        assertEquals(212.dp, SubjectCardDesignTokens.ImageHeight)
        assertEquals(40.dp, SubjectCardDesignTokens.FooterHeight)
        assertEquals(252.dp, SubjectCardDesignTokens.TotalHeight)
        assertEquals(18.dp, SubjectCardDesignTokens.CornerRadius)
        assertEquals(2.dp, SubjectCardDesignTokens.BorderWidth)
        assertEquals(6.dp, SubjectCardDesignTokens.ShadowElevation)
        assertEquals(4.dp, SubjectCardDesignTokens.CardElevation)
        assertEquals(
            SubjectCardDesignTokens.ImageHeight + SubjectCardDesignTokens.FooterHeight,
            SubjectCardDesignTokens.TotalHeight
        )
    }

    @Test
    fun `PDF routes distinguish URLs with colliding Java hash codes`() {
        val firstUrl = "https://example.com/Aa"
        val secondUrl = "https://example.com/BB"
        assertEquals(firstUrl.hashCode(), secondUrl.hashCode())

        val firstRoute = AppScreen.PdfViewer(firstUrl, "Study PDF").routeKey
        val secondRoute = AppScreen.PdfViewer(secondUrl, "Study PDF").routeKey

        assertNotEquals(firstRoute, secondRoute)
    }

    @Test
    fun `calculateContentDashboardMetrics excludes Current Affairs, duplicates, and wrong-tenant subjects`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val otherApp = "andhra-pradesh-ap-dsc-en"

        val subj1 = Subject(
            id = "subj-indian-polity",
            appId = targetApp,
            name = "Indian Polity",
            units = listOf(
                UnitModel(
                    id = "unit-1",
                    unitNumber = 1,
                    name = "Constitutional Framework",
                    topics = listOf(
                        TopicModel(id = "topic-1", name = "Preamble", practiceSetsCount = 3),
                        TopicModel(id = "topic-2", name = "Fundamental Rights", practiceSetsCount = 2)
                    )
                )
            )
        )
        val subj2 = Subject(
            id = "subj-economy",
            appId = targetApp,
            name = "Indian Economy",
            units = listOf(
                UnitModel(
                    id = "unit-2",
                    unitNumber = 1,
                    name = "National Income",
                    topics = listOf(
                        TopicModel(id = "topic-3", name = "GDP", practiceSetsCount = 4)
                    )
                )
            )
        )
        val duplicateSubj1 = subj1.copy(name = "Indian Polity (Duplicate)")
        val caById = Subject(id = "subj-current-affairs", appId = targetApp, name = "Current Affairs")
        val caByName = Subject(id = "custom-ca-node", appId = targetApp, name = "Current Affairs")
        val blankSubject = Subject(id = " ", appId = targetApp, name = " ")
        val wrongTenantSubject = Subject(id = "subj-dsc-only", appId = otherApp, name = "Child Pedagogy")

        val testSubjects = listOf(subj1, subj2, duplicateSubj1, caById, caByName, blankSubject, wrongTenantSubject)

        assertTrue(SampleData.isExcludedFromSubjectCount(caById))
        assertTrue(SampleData.isExcludedFromSubjectCount(caByName))
        assertTrue(SampleData.isExcludedFromSubjectCount(blankSubject))
        assertFalse(SampleData.isExcludedFromSubjectCount(subj1))

        val metrics = SampleData.calculateContentDashboardMetrics(
            subjects = testSubjects,
            questions = listOf(
                Question(
                    id = "metric-q1",
                    appId = targetApp,
                    subjectId = subj1.id,
                    questionText = "Polity question",
                    options = emptyMap(),
                    correctOption = "A"
                ),
                Question(
                    id = "metric-q2",
                    appId = targetApp,
                    subjectId = subj2.id,
                    questionText = "Economy question",
                    options = emptyMap(),
                    correctOption = "A"
                )
            ),
            monthlyCurrentAffairs = emptyList(),
            currentAffairsItems = emptyList(),
            appId = targetApp,
            practiceSetsCountForTopic = { _, _, topic -> topic.practiceSetsCount }
        )

        // Only 2 genuine subjects belong to targetApp; CA & duplicates & wrongApp excluded
        assertEquals(2, metrics.totalSubjects)
        assertEquals(2, metrics.totalUnits)
        assertEquals(3, metrics.totalTopics)
        assertEquals(9, metrics.totalSets)
        assertEquals(2, metrics.totalMcqs)
    }

    @Test
    fun `question counts exclude inactive orphaned and cross tenant content at every hierarchy level`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val otherApp = "andhra-pradesh-ap-dsc-en"
        val subject = Subject(
            id = "active-subject",
            appId = targetApp,
            name = "Polity",
            units = listOf(
                UnitModel(
                    id = "active-unit",
                    appId = targetApp,
                    name = "Constitution",
                    topics = listOf(TopicModel(id = "active-topic", appId = targetApp, name = "Preamble"))
                )
            )
        )
        val questions = listOf(
            Question("subject-q", targetApp, subject.id, questionText = "Subject-level", options = emptyMap(), correctOption = "A"),
            Question("unit-q", targetApp, subject.id, unitId = "active-unit", questionText = "Unit-level", options = emptyMap(), correctOption = "A"),
            Question("topic-q", targetApp, subject.id, unitId = "active-unit", topicId = "active-topic", questionText = "Topic-level", options = emptyMap(), correctOption = "A"),
            Question("all-scope-q", "ALL", subject.id, unitId = "active-unit", topicId = "active-topic", questionText = "Unscoped ALL", options = emptyMap(), correctOption = "A"),
            Question("inactive-q", targetApp, subject.id, unitId = "active-unit", topicId = "active-topic", questionText = "Inactive", options = emptyMap(), correctOption = "A", isActive = false),
            Question("orphan-unit-q", targetApp, subject.id, unitId = "deleted-unit", questionText = "Deleted unit", options = emptyMap(), correctOption = "A"),
            Question("deleted-subject-q", targetApp, "deleted-subject", questionText = "Deleted subject", options = emptyMap(), correctOption = "A"),
            Question("other-app-q", otherApp, subject.id, questionText = "Other app", options = emptyMap(), correctOption = "A")
        )

        SampleData.subjectsState.clear()
        SampleData.subjectsState.add(subject)
        SampleData.questionsState.clear()
        SampleData.questionsState.addAll(questions)
        SampleData.invalidateQuestionIndex()

        assertEquals(3, SampleData.getQuestionsCountForSubject(subject.id, targetApp))
        assertEquals(2, SampleData.getQuestionsCountForUnit(subject.id, "active-unit", targetApp))
        assertEquals(1, SampleData.getQuestionsCountForTopic(subject.id, "active-unit", "active-topic", targetApp))
        assertEquals(0, SampleData.getQuestionsCountForSubject(subject.id, otherApp))

        val metrics = SampleData.calculateContentDashboardMetrics(
            subjects = listOf(subject),
            questions = questions.filterNot { it.id == "all-scope-q" },
            monthlyCurrentAffairs = emptyList(),
            currentAffairsItems = emptyList(),
            appId = targetApp,
            practiceSetsCountForTopic = { _, _, _ -> 0 }
        )
        assertEquals(3, metrics.totalMcqs)
    }

    @Test
    fun `clearing cached question bank invalidates hierarchy index`() {
        val appId = "question-index-cache-test"
        val subject = Subject(
            id = "question-index-cache-subject",
            appId = appId,
            name = "Question Index"
        )
        val question = Question(
            id = "question-index-cache-question",
            appId = appId,
            subjectId = subject.id,
            questionText = "Cache invalidation",
            options = emptyMap(),
            correctOption = "A"
        )

        SampleData.subjectsState.clear()
        SampleData.subjectsState.add(subject)
        SampleData.questionsState.clear()
        SampleData.questionsState.add(question)
        SampleData.invalidateQuestionIndex()

        assertEquals(1, SampleData.getQuestionsCountForSubject(subject.id, appId))

        SampleData.clearAllCaches()

        assertEquals(1, SampleData.getQuestionsCountForSubject(subject.id, appId))
    }

    @Test
    fun `admin app switching preserves admin session and logged-in identity without signing out`() {
        val appA = "andhra-pradesh-appsc-group-2-en"
        val appB = "andhra-pradesh-ap-dsc-en"

        SampleData.setActiveApp(appA)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN
        )
        SampleData.isInAdminPortalState.value = true
        SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
            name = "Admin User",
            email = "sobhadhanaraju2@gmail.com",
            role = UserRole.ADMIN,
            isLoggedIn = true,
            targetAppId = appA
        )

        // Switch app inside Admin Panel
        SampleData.setActiveApp(appB, preserveAdminSession = true)

        assertEquals("andhra-pradesh-ap-dsc", SampleData.currentActiveAppId.value)
        assertTrue("Admin session must remain authenticated across app switch", AdminSessionManager.isAdminLoggedIn(context))
        assertTrue("User profile isLoggedIn must not be cleared during Admin switch", SampleData.sampleUserProfile.isLoggedIn)
        assertEquals(UserRole.ADMIN, SampleData.sampleUserProfile.role)
        assertEquals(appA, SampleData.sampleUserProfile.targetAppId)
    }

    @Test
    fun `regular non-admin app switch continues strict cross-tenant session isolation`() {
        val appA = "andhra-pradesh-appsc-group-2-en"
        val appB = "andhra-pradesh-ap-dsc-en"

        SampleData.setActiveApp(appA)
        AdminSessionManager.logout(context)
        SampleData.isInAdminPortalState.value = false
        SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
            name = "Student A",
            email = "student@example.com",
            role = UserRole.USER,
            isLoggedIn = true,
            targetAppId = appA
        )

        // Switch app as a regular user -> session must be isolated (cleared for mismatched tenant)
        SampleData.setActiveApp(appB, preserveAdminSession = false)

        assertEquals("andhra-pradesh-ap-dsc", SampleData.currentActiveAppId.value)
        assertFalse("Regular user session must not carry over to a different tenant app", SampleData.sampleUserProfile.isLoggedIn)
    }

    @Test
    fun `syllabusViewModel emits Success immediately from in-memory cache and preserves other tenants`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val otherApp = "andhra-pradesh-ap-dsc-en"

        SampleData.subjectsState.clear()
        SampleData.subjectsState.addAll(
            listOf(
                Subject(id = "s-target-1", appId = targetApp, name = "Polity"),
                Subject(id = "s-other-1", appId = otherApp, name = "Pedagogy")
            )
        )

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AppRepository(db, targetApp)
            val viewModel = SyllabusViewModel(repo)
            viewModel.loadSubjects(targetApp)

            val uiState = viewModel.uiState.value
            assertTrue("Expected immediate Success state from memory cache", uiState is SyllabusUiState.Success)
            val emitted = (uiState as SyllabusUiState.Success).subjects
            assertEquals(1, emitted.size)
            assertEquals("s-target-1", emitted.first().id)
            assertTrue(
                "Other tenant subjects must remain preserved in memory",
                SampleData.subjectsState.any { it.id == "s-other-1" && it.appId == otherApp }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `replacing syllabus cache removes deleted subjects without clearing another app`() = runBlocking {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val otherApp = "andhra-pradesh-ap-dsc-en"
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = AppRepository(db, targetApp)
            db.subjectDao().insertSubjects(
                listOf(
                    Subject(id = "deleted-subject", appId = targetApp, name = "Deleted").toEntity(),
                    Subject(id = "other-app-subject", appId = otherApp, name = "Preserved").toEntity()
                )
            )

            repository.replaceCachedSubjectsForApp(emptyList())

            val cached = db.subjectDao().getAllSubjects().first()
            assertFalse(cached.any { it.appId == targetApp })
            assertTrue(cached.any { it.id == "other-app-subject" && it.appId == otherApp })
        } finally {
            db.close()
        }
    }

    @Test
    fun `replacing app syllabus preserves other tenant subjects and refreshes the selected app`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val otherApp = "andhra-pradesh-ap-dsc-en"
        SampleData.subjectsState.clear()
        SampleData.subjectsState.addAll(
            listOf(
                Subject(id = "stale-target", appId = targetApp, name = "Stale"),
                Subject(id = "other-tenant", appId = otherApp, name = "Other")
            )
        )

        SampleData.replaceSubjectsForApp(
            targetApp,
            listOf(Subject(id = "fresh-target", appId = targetApp, name = "Fresh"))
        )

        assertEquals(listOf("fresh-target"), SampleData.getSubjectsForApp(targetApp).map { it.id })
        assertEquals(listOf("other-tenant"), SampleData.getSubjectsForApp(otherApp).map { it.id })
    }
}
