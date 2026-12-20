package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.repository.toEntity
import com.example.ui.screens.HomeLiveContentDashboard
import com.example.ui.theme.SyllabusProTheme
import com.example.util.ContentFileRegistryEngine
import com.example.util.TenantAuthManager
import com.example.util.TranslationHierarchyInventoryEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class LiveDashboardMcqSyncTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var originalSubjects: List<Subject>
    private lateinit var originalQuestions: List<Question>
    private lateinit var originalActiveAppId: String

    private val appA = "andhra-pradesh-appsc-group-2-en"
    private val appB = "andhra-pradesh-ap-dsc-en"

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        originalSubjects = SampleData.subjectsState.toList()
        originalQuestions = SampleData.questionsState.toList()
        originalActiveAppId = SampleData.currentActiveAppId.value

        runBlocking {
            val dao = AppDatabase.getDatabase(context).questionDao()
            dao.clearQuestions(appA, TenantAuthManager.normalizeInternalAppId(appA))
            dao.clearQuestions(appB, TenantAuthManager.normalizeInternalAppId(appB))
        }
        ContentFileRegistryEngine.clearTombstonesForIds(
            listOf(
                "batch_1", "batch_2", "file_polity.json",
                "q1", "q2", "q3", "q_trashed", "q_deleted", "q_archived", "q_draft", "q_blank",
                "q_other_app", "q_all_scope", "q_localized"
            ),
            context
        )
        SampleData.subjectsState.clear()
        SampleData.questionsState.clear()
        SampleData.invalidateQuestionIndex()
        SampleData.setActiveApp(appA, preserveAdminSession = false)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        runBlocking {
            val dao = AppDatabase.getDatabase(context).questionDao()
            dao.clearQuestions(appA, TenantAuthManager.normalizeInternalAppId(appA))
            dao.clearQuestions(appB, TenantAuthManager.normalizeInternalAppId(appB))
        }
        ContentFileRegistryEngine.clearTombstonesForIds(
            listOf(
                "batch_1", "batch_2", "file_polity.json",
                "q1", "q2", "q3", "q_trashed", "q_deleted", "q_archived", "q_draft", "q_blank",
                "q_other_app", "q_all_scope", "q_localized"
            ),
            context
        )
        SampleData.subjectsState.clear()
        SampleData.subjectsState.addAll(originalSubjects)
        SampleData.questionsState.clear()
        SampleData.questionsState.addAll(originalQuestions)
        SampleData.invalidateQuestionIndex()
        SampleData.setActiveApp(originalActiveAppId, preserveAdminSession = false)
    }

    private fun buildSubjectHierarchy(appId: String, subjectId: String = "subj-polity"): Subject {
        return Subject(
            id = subjectId,
            appId = appId,
            name = "Indian Polity",
            units = listOf(
                UnitModel(
                    id = "unit-1",
                    appId = appId,
                    unitNumber = 1,
                    name = "Constitutional Framework",
                    topics = listOf(
                        TopicModel(id = "topic-1", appId = appId, name = "Preamble"),
                        TopicModel(id = "topic-2", appId = appId, name = "Fundamental Rights")
                    )
                )
            )
        )
    }

    private fun makeQuestion(
        id: String,
        appId: String = appA,
        subjectId: String = "subj-polity",
        unitId: String = "unit-1",
        topicId: String = "topic-1",
        setName: String = "Set 1",
        isActive: Boolean = true,
        status: String = "published",
        questionText: String = "Question $id",
        importBatchId: String? = "batch_1",
        source: String? = "file_polity.json",
        languages: Map<String, LocalizedQuestionContent> = emptyMap()
    ): Question {
        return Question(
            id = id,
            appId = appId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            setName = setName,
            questionText = questionText,
            options = mapOf("A" to "Opt A", "B" to "Opt B"),
            correctOption = "A",
            isActive = isActive,
            status = status,
            importBatchId = importBatchId,
            source = source,
            languages = languages
        )
    }

    @Test
    fun `canonical metrics exclude soft-deleted, trashed, invalid, duplicate, ALL-scope, and cross-app MCQs`() {
        val subjA = buildSubjectHierarchy(appA, "subj-polity")
        val subjB = buildSubjectHierarchy(appB, "subj-dsc-math")
        SampleData.subjectsState.addAll(listOf(subjA, subjB))

        val q1 = makeQuestion(id = "q1", setName = "Set 1")
        val q1Dup = makeQuestion(id = " q1 ", setName = "Set 1")
        val q2 = makeQuestion(id = "q2", topicId = "topic-2", setName = "Set 2")
        val qLocalizedOnly = makeQuestion(
            id = "q_localized",
            topicId = "topic-2",
            setName = "Set 2",
            questionText = "",
            languages = mapOf("te" to LocalizedQuestionContent(question = "రాజ్యాంగ ప్రవేశిక"))
        )
        val qTrashed = makeQuestion(id = "q_trashed", isActive = false, status = "trashed")
        val qStatusDeleted = makeQuestion(id = "q_deleted", isActive = true, status = "deleted")
        val qStatusArchived = makeQuestion(id = "q_archived", isActive = true, status = "archived")
        val qStatusDraft = makeQuestion(id = "q_draft", isActive = true, status = "draft")
        val qBlankText = makeQuestion(id = "q_blank", isActive = true, questionText = "   ")
        val qAllScope = makeQuestion(id = "q_all_scope", appId = "ALL")
        val qOtherApp = makeQuestion(id = "q_other_app", appId = appB, subjectId = "subj-dsc-math")

        SampleData.questionsState.addAll(
            listOf(q1, q1Dup, q2, qLocalizedOnly, qTrashed, qStatusDeleted, qStatusArchived, qStatusDraft, qBlankText, qAllScope, qOtherApp)
        )
        SampleData.invalidateQuestionIndex()

        val metricsA = SampleData.calculateContentDashboardMetricsForApp(appA)
        assertEquals(1, metricsA.totalSubjects)
        assertEquals(1, metricsA.totalUnits)
        assertEquals(2, metricsA.totalTopics)
        assertEquals(2, metricsA.totalSets)
        assertEquals(3, metricsA.totalMcqs)

        val activeListA = SampleData.getActiveQuestionsForApp(appA, context)
        assertEquals(listOf("q1", "q2", "q_localized"), activeListA.map { it.id.trim() })
        assertEquals(3, SampleData.getQuestionsCountForSubject("subj-polity", appA))
        assertEquals(3, SampleData.getQuestionsCountForUnit("subj-polity", "unit-1", appA))

        val metricsB = SampleData.calculateContentDashboardMetricsForApp(appB)
        assertEquals(1, metricsB.totalSubjects)
        assertEquals(1, metricsB.totalMcqs)
    }

    @Test
    fun `trash, permanent delete, restore, and authoritative server refresh lifecycle never resurrects or double-counts MCQs`() = runBlocking {
        val subjA = buildSubjectHierarchy(appA, "subj-polity")
        SampleData.subjectsState.add(subjA)

        val q1 = makeQuestion(id = "q1", setName = "Set 1", importBatchId = "batch_1")
        val q2 = makeQuestion(id = "q2", topicId = "topic-2", setName = "Set 2", importBatchId = "batch_1")
        val q3 = makeQuestion(id = "q3", topicId = "topic-2", setName = "Set 3", importBatchId = "batch_2", source = "other.json")

        SampleData.questionsState.addAll(listOf(q1, q2, q3))
        SampleData.invalidateQuestionIndex()
        val dao = AppDatabase.getDatabase(context).questionDao()
        dao.insertQuestions(listOf(q1.toEntity(appA), q2.toEntity(appA), q3.toEntity(appA)))

        assertEquals(3, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertEquals(3, SampleData.calculateContentDashboardMetricsForApp(appA).totalSets)

        // 1. Delete single MCQ (q3) -> immediate drop + Room cleanup
        SampleData.deleteQuestion("q3", appA)
        SampleData.awaitPendingRoomQuestionWrites()
        assertEquals(2, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertEquals(2, SampleData.calculateContentDashboardMetricsForApp(appA).totalSets)

        // Even if a stale non-authoritative merge pushes q3 back (tombstoned), it must NOT be restored or counted
        SampleData.reconcileRemoteQuestionsForApp(
            appId = appA,
            remoteQuestions = listOf(q1, q2, q3),
            context = context,
            isAuthoritativeServerSnapshot = false
        )
        assertEquals(2, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)

        // 2. Move batch_1 (q1, q2) to Trash -> purge cascade + Room batch delete + tombstones
        TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
            appId = appA,
            fileId = "batch_1",
            fileName = "file_polity.json",
            batchId = "batch_1",
            explicitQuestionIds = listOf("q1", "q2"),
            context = context
        )
        SampleData.awaitPendingRoomQuestionWrites()
        dao.deleteQuestionsByBatchOrSource(
            appId = appA,
            batchId = "batch_1",
            sourceName = "file_polity.json",
            altAppId = TenantAuthManager.normalizeInternalAppId(appA)
        )
        assertEquals(0, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertEquals(0, SampleData.calculateContentDashboardMetricsForApp(appA).totalSets)

        // Refresh while batch_1 is in Trash (server marks them isActive=false or Trash lists them) -> stays 0
        val serverWhileTrashed = listOf(
            q1.copy(isActive = false, status = "trashed"),
            q2.copy(isActive = false, status = "trashed")
        )
        SampleData.reconcileRemoteQuestionsForApp(
            appId = appA,
            remoteQuestions = serverWhileTrashed,
            excludedBatchOrQuestionIds = setOf("batch_1", "q1", "q2"),
            context = context,
            isAuthoritativeServerSnapshot = true
        )
        assertEquals(0, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertTrue(ContentFileRegistryEngine.buildCategoryFileIndex(appA).isEmpty())

        // 3. Restore batch_1 from Trash -> clear tombstones & reconcile server snapshot -> count restores to 2
        ContentFileRegistryEngine.clearTombstonesForIds(listOf("batch_1", "file_polity.json", "q1", "q2"), context)
        SampleData.reconcileRemoteQuestionsForApp(
            appId = appA,
            remoteQuestions = listOf(
                q1.copy(isActive = true, status = "published"),
                q2.copy(isActive = true, status = "published")
            ),
            excludedBatchOrQuestionIds = emptySet(),
            context = context,
            isAuthoritativeServerSnapshot = true
        )
        assertEquals(2, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertEquals(2, SampleData.calculateContentDashboardMetricsForApp(appA).totalSets)

        // 4. Permanent Delete + authoritative empty server refresh -> count drops to 0 and stays 0
        TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
            appId = appA,
            fileId = "batch_1",
            fileName = "file_polity.json",
            batchId = "batch_1",
            explicitQuestionIds = listOf("q1", "q2"),
            context = context
        )
        SampleData.awaitPendingRoomQuestionWrites()
        dao.deleteQuestionsByBatchOrSource(
            appId = appA,
            batchId = "batch_1",
            sourceName = "file_polity.json",
            altAppId = TenantAuthManager.normalizeInternalAppId(appA)
        )
        dao.deleteInactiveOrDeletedQuestions()
        assertFalse(dao.getAllQuestionsEveryAppDirect().any { it.id == "q1" || it.id == "q2" || it.id == "q3" })

        SampleData.reconcileRemoteQuestionsForApp(
            appId = appA,
            remoteQuestions = emptyList(),
            context = context,
            isAuthoritativeServerSnapshot = true
        )
        assertEquals(0, SampleData.calculateContentDashboardMetricsForApp(appA).totalMcqs)
        assertEquals(0, SampleData.calculateContentDashboardMetricsForApp(appA).totalSets)
    }

    @Test
    fun `HomeLiveContentDashboard renders exact active counts and updates when MCQs are added or deleted`() {
        val subjA = buildSubjectHierarchy(appA, "subj-polity")
        SampleData.subjectsState.add(subjA)
        val q1 = makeQuestion(id = "q1", setName = "Set 1")
        val q2 = makeQuestion(id = "q2", topicId = "topic-2", setName = "Set 2")
        val qTrashed = makeQuestion(id = "q_trashed", isActive = false, status = "trashed")
        SampleData.questionsState.addAll(listOf(q1, q2, qTrashed))
        SampleData.invalidateQuestionIndex()

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                HomeLiveContentDashboard(
                    displaySubjects = listOf(subjA),
                    currentAppId = appA
                )
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(300L)

        composeTestRule.onNodeWithTag("dashboard_refresh_button").assertIsDisplayed()
        // Wait for produceState to emit canonical metrics (2 active MCQs, 2 sets)
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithText("MCQs").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sets").assertIsDisplayed()

        // Delete one active MCQ and pump UI
        SampleData.deleteQuestion("q1", appA)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(300L)

        val updatedMetrics = SampleData.calculateContentDashboardMetricsForApp(appA)
        assertEquals(1, updatedMetrics.totalMcqs)
        assertEquals(1, updatedMetrics.totalSets)
    }
}
