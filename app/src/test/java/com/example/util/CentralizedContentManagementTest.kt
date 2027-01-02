package com.example.util

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.ContentFileCategoryTab
import com.example.model.ContentLevel
import com.example.model.ContentSubscriptionAccess
import com.example.model.CurrentAffair
import com.example.model.LocalizedQuestionContent
import com.example.model.ManagedContentAssetType
import com.example.model.Question
import com.example.model.Subject
import com.example.model.SynchronizedDeletionMode
import com.example.model.TopicModel
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnitModel
import com.example.ui.screens.AdminContentFileManagerSection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class CentralizedContentManagementTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    private val appA = "appsc_group2"
    private val appB = "tspsc_group2"
    private val subjIdA = "ccm_subj_a"
    private val unitIdA = "ccm_unit_a"
    private val topicIdA = "ccm_topic_a"
    private val subjIdB = "ccm_subj_b"
    private val unitIdB = "ccm_unit_b"
    private val topicIdB = "ccm_topic_b"
    private val topicMismatchIdB = "ccm_topic_b_mismatch"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        SharedContentReferenceManager.resetForTesting(context)
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        UrlArticleContentEngine.clearCachesForTesting(context)
        cleanupTestEntities()

        if (SampleData.appsListState.none { TenantAuthManager.normalizeInternalAppId(it.id) == appA }) {
            SampleData.appsListState.add(
                AppTenantModel(
                    id = appA,
                    name = "APPSC Group 2",
                    shortName = "APPSC G2",
                    category = "Andhra Pradesh",
                    examName = "APPSC Group 2",
                    region = "Andhra Pradesh"
                )
            )
        }
        if (SampleData.appsListState.none { TenantAuthManager.normalizeInternalAppId(it.id) == appB }) {
            SampleData.appsListState.add(
                AppTenantModel(
                    id = appB,
                    name = "TSPSC Group 2",
                    shortName = "TSPSC G2",
                    category = "Telangana",
                    examName = "TSPSC Group 2",
                    region = "Telangana"
                )
            )
        }

        SampleData.subjectsState.add(
            Subject(
                id = subjIdA,
                appId = appA,
                name = "Indian History",
                category = "prelims",
                categories = listOf("prelims"),
                units = listOf(
                    UnitModel(
                        id = unitIdA,
                        appId = appA,
                        name = "Ancient India",
                        unitNumber = 1,
                        topics = listOf(
                            TopicModel(id = topicIdA, appId = appA, name = "Mauryan Empire", displayOrder = 1)
                        ),
                        displayOrder = 1
                    )
                ),
                displayOrder = 1
            )
        )

        SampleData.subjectsState.add(
            Subject(
                id = subjIdB,
                appId = appB,
                name = "Indian History",
                category = "prelims",
                categories = listOf("prelims"),
                units = listOf(
                    UnitModel(
                        id = unitIdB,
                        appId = appB,
                        name = "Ancient India",
                        unitNumber = 1,
                        topics = listOf(
                            TopicModel(id = topicIdB, appId = appB, name = "Mauryan Empire", displayOrder = 1),
                            TopicModel(id = topicMismatchIdB, appId = appB, name = "Gupta Empire", displayOrder = 2)
                        ),
                        displayOrder = 1
                    )
                ),
                displayOrder = 1
            )
        )
    }

    @After
    fun tearDown() {
        cleanupTestEntities()
        SharedContentReferenceManager.resetForTesting(context)
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        UrlArticleContentEngine.clearCachesForTesting(context)
    }

    private fun cleanupTestEntities() {
        SampleData.subjectsState.removeAll { it.id == subjIdA || it.id == subjIdB }
        SampleData.questionsState.removeAll {
            it.id.startsWith("ccm_") ||
                it.id.startsWith("ref_") ||
                it.subjectId == subjIdA ||
                it.subjectId == subjIdB
        }
        SampleData.currentAffairsState.removeAll { it.id.startsWith("ccm_ca_") }
        SampleData.invalidateQuestionIndex()
    }

    private fun buildSampleQuestions(
        prefix: String,
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        batchId: String,
        fileName: String,
        includeStatuses: Boolean = false
    ): List<Question> {
        val q1Text = "Who founded the Mauryan Empire?"
        val q1Opts = mapOf("A" to "Chandragupta Maurya", "B" to "Ashoka", "C" to "Bindusara", "D" to "Bimbisara")
        val q2Text = "Which edict mentions the Kalinga War?"
        val q2Opts = mapOf("A" to "Rock Edict XIII", "B" to "Rock Edict I", "C" to "Pillar Edict VII", "D" to "Minor Rock Edict")

        val base = mutableListOf(
            Question(
                id = "${prefix}_1",
                appId = appId,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId,
                contentLevel = "TOPIC",
                importBatchId = batchId,
                source = fileName,
                questionText = q1Text,
                options = q1Opts,
                correctOption = "A",
                explanation = "Chandragupta Maurya founded the empire in 322 BCE.",
                contentHash = SyllabusJsonParser.calculateQuestionHash(q1Text, q1Opts),
                languages = if (includeStatuses) {
                    mapOf(
                        "en" to LocalizedQuestionContent(q1Text, q1Opts, "Founded in 322 BCE.", translationStatus = "APPROVED", isVerified = true),
                        "te" to LocalizedQuestionContent("మౌర్య సామ్రాజ్యాన్ని ఎవరు స్థాపించారు?", q1Opts, "322 BCEలో స్థాపించారు.", translationStatus = "APPROVED", isVerified = true)
                    )
                } else emptyMap()
            ),
            Question(
                id = "${prefix}_2",
                appId = appId,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId,
                contentLevel = "TOPIC",
                importBatchId = batchId,
                source = fileName,
                questionText = q2Text,
                options = q2Opts,
                correctOption = "A",
                explanation = "Major Rock Edict XIII describes the Kalinga conquest.",
                contentHash = SyllabusJsonParser.calculateQuestionHash(q2Text, q2Opts),
                languages = if (includeStatuses) {
                    mapOf(
                        "en" to LocalizedQuestionContent(q2Text, q2Opts, "Major Rock Edict XIII.", translationStatus = "APPROVED", isVerified = true),
                        "te" to LocalizedQuestionContent("", emptyMap(), "", translationStatus = "FAILED", isVerified = false)
                    )
                } else emptyMap()
            )
        )
        if (includeStatuses) {
            base.add(
                Question(
                    id = "${prefix}_3",
                    appId = appId,
                    subjectId = subjectId,
                    unitId = unitId,
                    topicId = topicId,
                    contentLevel = "TOPIC",
                    importBatchId = batchId,
                    source = fileName,
                    questionText = "Capital of Mauryas?",
                    options = mapOf("A" to "Pataliputra", "B" to "Ujjain", "C" to "Taxila", "D" to "Tosali"),
                    correctOption = "A",
                    languages = mapOf(
                        "te" to LocalizedQuestionContent("మౌర్యుల రాజధాని ఏది?", mapOf("A" to "పాటలీపుత్రం"), "", translationStatus = "REJECTED", isVerified = false)
                    )
                )
            )
            base.add(
                Question(
                    id = "${prefix}_4",
                    appId = appId,
                    subjectId = subjectId,
                    unitId = unitId,
                    topicId = topicId,
                    contentLevel = "TOPIC",
                    importBatchId = batchId,
                    source = fileName,
                    questionText = "Author of Arthashastra?",
                    options = mapOf("A" to "Kautilya", "B" to "Megasthenes", "C" to "Visakhadatta", "D" to "Panini"),
                    correctOption = "A",
                    languages = mapOf(
                        "te" to LocalizedQuestionContent("అర్థశాస్త్ర రచయిత ఎవరు?", mapOf("A" to "కౌటిల్యుడు"), "", translationStatus = "PENDING", isVerified = false)
                    )
                )
            )
        }
        return base
    }

    @Test
    fun folderOrganization_groupsHierarchyAndCurrentAffairsMonthsAccurately() {
        val qs = buildSampleQuestions(
            prefix = "ccm_folder",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            batchId = "batch_folder_01",
            fileName = "maurya_set1.json",
            includeStatuses = true
        )
        SampleData.questionsState.addAll(qs)
        SampleData.currentAffairsState.add(
            CurrentAffair(
                id = "ccm_ca_nov",
                appId = appA,
                title = "RBI Monetary Policy Review",
                content = "Repo rate maintained.",
                year = "2026",
                month = "November",
                publishedDate = "2026-11-15",
                status = "PUBLISHED"
            )
        )
        SampleData.invalidateQuestionIndex()

        val index = ContentFileRegistryEngine.buildCategoryFileIndex(appA)
        val jsonRec = index.firstOrNull { it.importBatchId == "batch_folder_01" }
        assertNotNull(jsonRec)
        assertTrue(jsonRec!!.category.folderPath.contains("Indian History / Ancient India / Mauryan Empire"))
        assertTrue(jsonRec.originalFolderPath.endsWith("/ Original Files"))
        val teFolder = jsonRec.translatedFolderPaths["te"].orEmpty()
        assertTrue(teFolder.endsWith("/ Translated Files (Telugu)"))

        val caRec = index.firstOrNull { it.linkedArticleId == "ccm_ca_nov" }
        assertNotNull(caRec)
        assertTrue(caRec!!.category.isCurrentAffairs)
        assertTrue(caRec.category.folderPath.contains("Current Affairs / 2026 / November"))
    }

    @Test
    fun separateCategoriesAndOncePerFileStats_preventDoubleCounting() {
        val qs = buildSampleQuestions(
            prefix = "ccm_stats",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            batchId = "batch_stats_01",
            fileName = "maurya_stats.json",
            includeStatuses = true
        )
        SampleData.questionsState.addAll(qs)
        SampleData.invalidateQuestionIndex()

        val records = ContentFileRegistryEngine.buildCategoryFileIndex(appA)
            .filter { it.importBatchId == "batch_stats_01" }
        assertEquals(1, records.size)
        val rec = records.first()

        // 4 MCQs: q1 APPROVED (translated+approved), q2 FAILED, q3 REJECTED, q4 PENDING with translated content
        assertEquals(2, rec.stats.successfullyTranslated)
        assertEquals(1, rec.stats.approvedMcqs)
        assertEquals(1, rec.stats.failed)
        assertEquals(1, rec.stats.rejected)
        assertEquals(1, rec.stats.pending)

        // Category filters
        assertEquals(1, ContentFileRegistryEngine.filterByCategoryTab(records, ContentFileCategoryTab.ORIGINAL_FILES).size)
        assertEquals(1, ContentFileRegistryEngine.filterByCategoryTab(records, ContentFileCategoryTab.TRANSLATED_FILES).size)
        assertEquals(1, ContentFileRegistryEngine.filterByCategoryTab(records, ContentFileCategoryTab.APPROVED).size)
        assertEquals(1, ContentFileRegistryEngine.filterByCategoryTab(records, ContentFileCategoryTab.REJECTED).size)
        assertEquals(1, ContentFileRegistryEngine.filterByCategoryTab(records, ContentFileCategoryTab.FAILED).size)

        // Once-per-file aggregation deduplicates by fileId even if record appears twice
        val agg = ContentFileRegistryEngine.computeDeduplicatedAggregateStats(records + records)
        assertEquals(2, agg.successfullyTranslated)
        assertEquals(1, agg.approvedMcqs)
        assertEquals(1, agg.failed)
        assertEquals(1, agg.rejected)
        assertEquals(1, agg.pending)
    }

    @Test
    fun duplicateDetection_usesContentHashAndTopicMatch_neverFilenameAlone() {
        val originalQs = buildSampleQuestions(
            prefix = "ccm_dup",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            batchId = "batch_orig_01",
            fileName = "shared_maurya.json",
            includeStatuses = false
        )
        SampleData.questionsState.addAll(originalQs)
        SampleData.invalidateQuestionIndex()

        val canonicalHash = SharedContentReferenceManager.computeCanonicalMcqPackageHash(originalQs)
        val targetA = UploadDestinationTarget(
            appId = appA,
            appName = "APPSC Group 2",
            subjectId = subjIdA,
            subjectName = "Indian History",
            unitId = unitIdA,
            unitName = "Ancient India",
            topicId = topicIdA,
            topicName = "Mauryan Empire",
            level = ContentLevel.TOPIC
        )
        SharedContentReferenceManager.registerOriginalJsonUpload(
            context = context,
            target = targetA,
            fileName = "shared_maurya.json",
            storagePath = "json_packages/$appA/batch_orig_01/shared_maurya.json",
            contentHash = canonicalHash,
            sizeBytes = 2048L,
            packageId = "batch_orig_01",
            questions = originalQs,
            jsonPayload = "[]"
        )

        val existingIndex = ContentFileRegistryEngine.buildCategoryFileIndex("ALL")

        // 1. Different content hash + SAME filename -> NOT a duplicate!
        val distinctQs = listOf(
            Question(
                id = "ccm_distinct_1",
                appId = appA,
                subjectId = subjIdA,
                unitId = unitIdA,
                topicId = topicIdA,
                questionText = "Completely different question about Indus Valley?",
                options = mapOf("A" to "Harappa", "B" to "Mohenjodaro", "C" to "Lothal", "D" to "Kalibangan"),
                correctOption = "A"
            )
        )
        val distinctHash = SharedContentReferenceManager.computeCanonicalMcqPackageHash(distinctQs)
        val resDistinct = SharedContentReferenceManager.detectDuplicateOrSharedMatch(
            contentHash = distinctHash,
            fileName = "shared_maurya.json",
            target = targetA,
            existingRecords = existingIndex
        )
        assertNull(resDistinct.sameAppExactDuplicate)
        assertFalse(resDistinct.canReuseAsSharedReference)
        assertTrue(resDistinct.filenameOnlyMatchIgnored)

        // 2. Same content hash + DIFFERENT filename -> same-app duplicate
        val resSameApp = SharedContentReferenceManager.detectDuplicateOrSharedMatch(
            contentHash = canonicalHash,
            fileName = "renamed_file.json",
            target = targetA,
            existingRecords = existingIndex
        )
        assertNotNull(resSameApp.sameAppExactDuplicate)

        // 3. Same content hash + matching Topic in App B -> eligible for Shared Content Reference reuse
        val targetBMatch = UploadDestinationTarget(
            appId = appB,
            appName = "TSPSC Group 2",
            subjectId = subjIdB,
            subjectName = "Indian History",
            unitId = unitIdB,
            unitName = "Ancient India",
            topicId = topicIdB,
            topicName = "Mauryan Empire",
            level = ContentLevel.TOPIC
        )
        val resCrossMatch = SharedContentReferenceManager.detectDuplicateOrSharedMatch(
            contentHash = canonicalHash,
            fileName = "different_name_for_tspsc.json",
            target = targetBMatch,
            existingRecords = existingIndex
        )
        assertTrue(resCrossMatch.canReuseAsSharedReference)
        assertNull(resCrossMatch.sameAppExactDuplicate)

        // 4. Same content hash + MISMATCHED Topic in App B -> NOT eligible for shared reference reuse
        val targetBMismatch = targetBMatch.copy(
            topicId = topicMismatchIdB,
            topicName = "Gupta Empire"
        )
        val resMismatch = SharedContentReferenceManager.detectDuplicateOrSharedMatch(
            contentHash = canonicalHash,
            fileName = "shared_maurya.json",
            target = targetBMismatch,
            existingRecords = existingIndex
        )
        assertFalse(resMismatch.canReuseAsSharedReference)
        val reuseMismatch = SharedContentReferenceManager.reuseSharedContentForTargetApp(
            context = context,
            sourceRecord = existingIndex.first { it.importBatchId == "batch_orig_01" },
            target = targetBMismatch
        )
        assertTrue(reuseMismatch.isFailure)
    }

    @Test
    fun duplicateTranslationPrevention_reusesExistingTranslationAndStoresStructuredArtifact() = runBlocking {
        val qText = "Which Mauryan ruler convened the Third Buddhist Council?"
        val qOpts = mapOf("A" to "Ashoka", "B" to "Chandragupta", "C" to "Dasharatha", "D" to "Brihadratha")
        val qHash = SyllabusJsonParser.calculateQuestionHash(qText, qOpts)

        val sourceQ = Question(
            id = "ccm_trans_src",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            importBatchId = "batch_trans_src",
            source = "council_src.json",
            questionText = qText,
            options = qOpts,
            correctOption = "A",
            contentHash = qHash,
            languages = mapOf(
                "en" to LocalizedQuestionContent(qText, qOpts, "Held at Pataliputra.", translationStatus = "APPROVED", isVerified = true),
                "te" to LocalizedQuestionContent(
                    question = "మూడవ బౌద్ధ సంగీతిని ఏ మౌర్య పాలకుడు నిర్వహించాడు?",
                    options = mapOf("A" to "అశోకుడు", "B" to "చంద్రగుప్తుడు", "C" to "దశరథుడు", "D" to "బృహద్రథుడు"),
                    explanation = "పాటలీపుత్రంలో జరిగింది.",
                    translationStatus = "APPROVED",
                    isVerified = true
                )
            )
        )
        val targetQ = Question(
            id = "ccm_trans_target",
            appId = appB,
            subjectId = subjIdB,
            unitId = unitIdB,
            topicId = topicIdB,
            importBatchId = "batch_trans_target",
            source = "council_copy.json",
            questionText = qText,
            options = qOpts,
            correctOption = "A",
            contentHash = qHash
        )
        SampleData.questionsState.addAll(listOf(sourceQ, targetQ))
        SampleData.invalidateQuestionIndex()

        // Lock check
        assertTrue(SharedContentReferenceManager.tryAcquireTranslationLock(qHash, "te"))
        assertFalse(SharedContentReferenceManager.tryAcquireTranslationLock(qHash, "te"))
        SharedContentReferenceManager.releaseTranslationLock(qHash, "te")

        val translatedCount = MultilingualExamManager.autoTranslateMissingQuestionsForExam(
            examIdOrAppId = appB,
            questions = listOf(targetQ),
            targetLangCode = "te"
        )
        assertEquals(1, translatedCount)
        val refreshedTarget = SampleData.questionsState.first { it.id == targetQ.id }
        val teLoc = refreshedTarget.languages["te"]
        assertNotNull(teLoc)
        assertEquals("మూడవ బౌద్ధ సంగీతిని ఏ మౌర్య పాలకుడు నిర్వహించాడు?", teLoc!!.question)

        // Verify duplicate translation skip was audited & structured artifact was stored in Translated Files folder
        val logs = SharedContentReferenceManager.auditLogsState.value
        assertTrue(logs.any { it.actionType == "TRANSLATION_SKIPPED_DUPLICATE" })
        val artifacts = SharedContentReferenceManager.translatedArtifactsState.value
        assertTrue(artifacts.any { it.appId == appB && it.languageCode == "te" && it.folderPath.contains("Translated Files (Telugu)") })
    }

    @Test
    fun sharedReference_independentControlsAndReferenceSafeCascadeDeletion() = runBlocking {
        val qs = buildSampleQuestions(
            prefix = "ccm_share",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            batchId = "batch_shared_01",
            fileName = "maurya_shared.json",
            includeStatuses = true
        )
        SampleData.questionsState.addAll(qs)
        SampleData.invalidateQuestionIndex()

        val hash = SharedContentReferenceManager.computeCanonicalMcqPackageHash(qs)
        val targetA = UploadDestinationTarget(
            appId = appA,
            appName = "APPSC Group 2",
            subjectId = subjIdA,
            subjectName = "Indian History",
            unitId = unitIdA,
            unitName = "Ancient India",
            topicId = topicIdA,
            topicName = "Mauryan Empire",
            level = ContentLevel.TOPIC
        )
        SharedContentReferenceManager.registerOriginalJsonUpload(
            context = context,
            target = targetA,
            fileName = "maurya_shared.json",
            storagePath = "json_packages/$appA/batch_shared_01/maurya_shared.json",
            contentHash = hash,
            sizeBytes = 4096L,
            packageId = "batch_shared_01",
            questions = qs,
            jsonPayload = "[]"
        )

        val sourceRecord = ContentFileRegistryEngine.buildCategoryFileIndex(appA)
            .first { it.importBatchId == "batch_shared_01" }
        val targetB = UploadDestinationTarget(
            appId = appB,
            appName = "TSPSC Group 2",
            subjectId = subjIdB,
            subjectName = "Indian History",
            unitId = unitIdB,
            unitName = "Ancient India",
            topicId = topicIdB,
            topicName = "Mauryan Empire",
            level = ContentLevel.TOPIC
        )

        val reuseResult = SharedContentReferenceManager.reuseSharedContentForTargetApp(
            context = context,
            sourceRecord = sourceRecord,
            target = targetB
        )
        assertTrue(reuseResult.isSuccess)
        val asset = reuseResult.getOrThrow()
        assertEquals(2, asset.appBindings.size)

        val recA = ContentFileRegistryEngine.buildCategoryFileIndex(appA).first { it.importBatchId == "batch_shared_01" }
        val recB = ContentFileRegistryEngine.buildCategoryFileIndex(appB).first { it.importBatchId == "batch_shared_01" }
        assertTrue(recA.isSharedAcrossApps)
        assertTrue(recB.isSharedAcrossApps)

        // Independent app-wise subscription access, visibility, and approval
        SharedContentReferenceManager.setAppSubscriptionAccess(context, recA, ContentSubscriptionAccess.FREE)
        SharedContentReferenceManager.setAppSubscriptionAccess(context, recB, ContentSubscriptionAccess.SUBSCRIPTION_REQUIRED)
        SharedContentReferenceManager.setAppVisibility(context, recA, visible = false)
        SharedContentReferenceManager.setAppApproval(context, recB, approved = false)

        // App A is FREE even though subjIdA has isPaid=true; App B requires subscription
        SampleData.currentActiveAppId.value = appA
        assertTrue(SampleData.hasAccessToContent(subjIdA, "batch_shared_01", appA))
        SampleData.currentActiveAppId.value = appB
        assertFalse(SampleData.hasAccessToContent(subjIdB, "batch_shared_01", appB))

        val refreshedA = ContentFileRegistryEngine.buildCategoryFileIndex(appA).first { it.importBatchId == "batch_shared_01" }
        val refreshedB = ContentFileRegistryEngine.buildCategoryFileIndex(appB).first { it.importBatchId == "batch_shared_01" }
        assertFalse(refreshedA.isVisibleToStudents)
        assertTrue(refreshedB.isVisibleToStudents)
        assertFalse(refreshedB.isApprovedForApp)

        // Deleting from App A detaches reference ONLY and preserves App B + shared asset
        val planA = ContentFileRegistryEngine.buildDeletionPlan(refreshedA)
        assertEquals(SynchronizedDeletionMode.DETACH_SHARED_REFERENCE, planA.deletionMode)
        val delA = ContentFileRegistryEngine.deleteJsonPackageFromContentUpload(context, "batch_shared_01", appA, syncToCloud = false)
        assertNotNull(delA)
        assertTrue(delA!!.detachedReferenceOnly)
        assertEquals(1, delA.remainingReferencingAppsCount)
        assertFalse(delA.deletedUnderlyingStorageFiles)
        assertTrue(SampleData.questionsState.none { it.appId == appA && it.importBatchId == "batch_shared_01" })
        assertTrue(SampleData.questionsState.any { it.appId == appB && it.importBatchId == "batch_shared_01" })
        assertNotNull(SharedContentReferenceManager.getSharedAssetById(asset.sharedContentId))

        // Deleting from App B (last remaining app) executes final cascade delete
        val remainingB = ContentFileRegistryEngine.buildCategoryFileIndex(appB).first { it.importBatchId == "batch_shared_01" }
        val delB = ContentFileRegistryEngine.performSynchronizedDelete(context, remainingB, syncToCloud = false)
        assertFalse(delB.detachedReferenceOnly)
        assertEquals(0, delB.remainingReferencingAppsCount)
        assertTrue(delB.deletedUnderlyingStorageFiles)
        assertTrue(SampleData.questionsState.none { it.importBatchId == "batch_shared_01" })
        assertNull(SharedContentReferenceManager.getSharedAssetById(asset.sharedContentId))

        // Audit logs preserve complete action trail
        val actionTypes = SharedContentReferenceManager.auditLogsState.value.map { it.actionType }
        assertTrue(actionTypes.contains("UPLOADED_ORIGINAL"))
        assertTrue(actionTypes.contains("REUSED_SHARED_REFERENCE"))
        assertTrue(actionTypes.contains("SUBSCRIPTION_ACCESS_CHANGED"))
        assertTrue(actionTypes.contains("DETACHED_SHARED_REFERENCE"))
        assertTrue(actionTypes.contains("CASCADE_DELETED_NO_REFS_REMAINING"))
    }

    @Test
    fun adminContentFileManagerUi_rendersCategoriesSharedControlsAndAuditDialog() {
        val qs = buildSampleQuestions(
            prefix = "ccm_ui",
            appId = appA,
            subjectId = subjIdA,
            unitId = unitIdA,
            topicId = topicIdA,
            batchId = "batch_ui_01",
            fileName = "ui_maurya.json",
            includeStatuses = true
        )
        SampleData.questionsState.addAll(qs)
        SampleData.invalidateQuestionIndex()

        val hash = SharedContentReferenceManager.computeCanonicalMcqPackageHash(qs)
        val targetA = UploadDestinationTarget(
            appId = appA,
            appName = "APPSC Group 2",
            subjectId = subjIdA,
            subjectName = "Indian History",
            unitId = unitIdA,
            unitName = "Ancient India",
            topicId = topicIdA,
            topicName = "Mauryan Empire",
            level = ContentLevel.TOPIC
        )
        SharedContentReferenceManager.registerOriginalJsonUpload(
            context = context,
            target = targetA,
            fileName = "ui_maurya.json",
            storagePath = "json_packages/$appA/batch_ui_01/ui_maurya.json",
            contentHash = hash,
            sizeBytes = 1024L,
            packageId = "batch_ui_01",
            questions = qs,
            jsonPayload = "[]"
        )

        val record = ContentFileRegistryEngine.buildCategoryFileIndex(appA).first { it.importBatchId == "batch_ui_01" }
        composeTestRule.setContent {
            AdminContentFileManagerSection(selectedAppId = appA)
        }

        // Category tabs & card & controls are rendered
        composeTestRule.onNodeWithTag("category_tab_ALL").assertExists()
        composeTestRule.onNodeWithTag("category_tab_ORIGINAL_FILES").assertExists()
        composeTestRule.onNodeWithTag("category_tab_TRANSLATED_FILES").assertExists()
        composeTestRule.onNodeWithTag("category_tab_APPROVED").assertExists()
        composeTestRule.onNodeWithTag("category_tab_REJECTED").assertExists()
        composeTestRule.onNodeWithTag("category_tab_FAILED").assertExists()

        composeTestRule.onNodeWithTag("file_card_${record.fileId}").assertExists()
        composeTestRule.onNodeWithTag("toggle_visibility_${record.fileId}").assertExists()
        composeTestRule.onNodeWithTag("toggle_approval_${record.fileId}").assertExists()
        composeTestRule.onNodeWithTag("cycle_subscription_${record.fileId}").assertExists()
        composeTestRule.onNodeWithTag("reuse_file_${record.fileId}").assertExists()

        // Open Audit Log dialog
        composeTestRule.onNodeWithTag("view_audit_logs_button").performClick()
        composeTestRule.onNodeWithText("UPLOADED_ORIGINAL", substring = true).assertIsDisplayed()
    }
}
