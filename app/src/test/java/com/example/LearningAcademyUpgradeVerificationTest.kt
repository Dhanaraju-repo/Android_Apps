package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.ConfigEnvironment
import com.example.model.CurrentAffair
import com.example.model.ExamType
import com.example.model.FileTranslationStats
import com.example.model.LocalizedQuestionContent
import com.example.model.ManagedContentAssetType
import com.example.model.Question
import com.example.model.ServiceConfigCategory
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnifiedExamConfig
import com.example.model.UpsertCentralizedConfigRequest
import com.example.model.WebUrlContentModel
import com.example.model.CentralizedConfigSecurityGuard
import com.example.repository.CulturalCarouselRepository
import com.example.ui.screens.AdminManualTranslationStudio
import com.example.ui.screens.AdminMultilingualStudioTab
import com.example.ui.screens.TranslationPaginationHelper
import com.example.util.AdminSessionManager
import com.example.util.ContentFileRegistryEngine
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.UniversalCurrentAffairsManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class LearningAcademyUpgradeVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        UrlArticleContentEngine.clearCachesForTesting(context)
        MultilingualExamManager.replaceUnifiedExams(null, MultilingualExamManager.defaultUnifiedExams())
        MultilingualExamManager.setActiveExam(context, "APPSC_GROUP_2")
        SampleData.currentActiveAppId.value = "APPSC_GROUP_2"
    }

    @After
    fun tearDown() {
        ContentFileRegistryEngine.clearTombstonesForTesting(context)
        UrlArticleContentEngine.clearCachesForTesting(context)
        SampleData.questionsState.removeAll { it.id.startsWith("UPGRADE_Q_") }
        SampleData.webUrlContentsState.removeAll { it.id.startsWith("upgrade_url_") }
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.removeAll { it.id.startsWith("upgrade_ca_url_") }
        SampleData.currentAffairsState.removeAll { it.id.startsWith("upgrade-ca-") }
    }

    @Test
    fun unifiedTwoLanguagePolicy_enforcesStateMotherTongueAndCentralHindiAndRemovesUrdu() {
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("ur"))
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("Urdu"))
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("اردو"))

        // State Government Apps -> English + State's Official Mother Language
        assertEquals(listOf("en", "te"), LanguagePolicyEngine.resolveTwoLanguageCodes("APPSC_GROUP_2"))
        val tnApp = AppTenantModel(
            id = "tamil-nadu-tnpsc-group-2-en",
            name = "TNPSC Group 2 (English)",
            shortName = "TNPSC G2",
            category = "Tamil Nadu",
            examName = "TNPSC Group 2",
            region = "Tamil Nadu"
        )
        assertEquals(listOf("en", "ta"), LanguagePolicyEngine.resolveTwoLanguageCodes(tnApp.id, app = tnApp))

        val kaApp = AppTenantModel(
            id = "karnataka-kpsc-kas-en",
            name = "KPSC KAS (English)",
            shortName = "KPSC KAS",
            category = "Karnataka",
            examName = "KPSC KAS",
            region = "Karnataka"
        )
        assertEquals(listOf("en", "kn"), LanguagePolicyEngine.resolveTwoLanguageCodes(kaApp.id, app = kaApp))

        // Central Government Apps -> strictly English + Hindi
        assertEquals(listOf("en", "hi"), LanguagePolicyEngine.resolveTwoLanguageCodes("SSC_MTS"))
        val upscApp = AppTenantModel(
            id = "central-upsc-cse-en",
            name = "UPSC CSE (English)",
            shortName = "UPSC CSE",
            category = "Central Govt",
            examName = "UPSC CSE",
            region = "India"
        )
        assertEquals(listOf("en", "hi"), LanguagePolicyEngine.resolveTwoLanguageCodes(upscApp.id, app = upscApp))

        // No Urdu allowed even if an incoming exam config declares "ur"
        val normalized = LanguagePolicyEngine.normalizeLanguageList(
            appId = "AP_DSC",
            rawCodes = listOf("en", "ur", "te", "hi"),
            examType = ExamType.STATE,
            stateName = "Andhra Pradesh"
        )
        assertEquals(listOf("en", "te"), normalized)
    }

    @Test
    fun translationPagination_capsAt25ItemsPerPageAndPreservesNavigation() {
        assertEquals(25, TranslationPaginationHelper.MAX_PAGE_SIZE)

        val questions = (1..60).map { i ->
            Question(
                id = "UPGRADE_Q_$i",
                appId = "APPSC_GROUP_2",
                subjectId = "POLITY",
                questionText = "Sample Question $i",
                options = mapOf("A" to "Opt A", "B" to "Opt B", "C" to "Opt C", "D" to "Opt D"),
                correctOption = "A",
                explanation = "Explanation $i"
            )
        }

        assertEquals(3, TranslationPaginationHelper.totalPagesFor(questions.size))

        val page1 = TranslationPaginationHelper.slicePage(questions, page = 1)
        val page2 = TranslationPaginationHelper.slicePage(questions, page = 2)
        val page3 = TranslationPaginationHelper.slicePage(questions, page = 3)

        assertEquals(25, page1.size)
        assertEquals("UPGRADE_Q_1", page1.first().id)
        assertEquals("UPGRADE_Q_25", page1.last().id)

        assertEquals(25, page2.size)
        assertEquals("UPGRADE_Q_26", page2.first().id)
        assertEquals("UPGRADE_Q_50", page2.last().id)

        assertEquals(10, page3.size)
        assertEquals("UPGRADE_Q_51", page3.first().id)
        assertEquals("UPGRADE_Q_60", page3.last().id)
    }

    @Test
    fun migrationUiControlsAreRemovedFromTranslationStudioNavigation() {
        composeTestRule.setContent {
            AdminMultilingualStudioTab()
        }

        // Core active tabs exist
        composeTestRule.onNodeWithText("Translate & Verify").assertIsDisplayed()
        composeTestRule.onNodeWithText("URL Articles").assertIsDisplayed()
        composeTestRule.onNodeWithText("MCQs & JSON").assertIsDisplayed()

        // Unnecessary migration features removed from Admin UI
        val removedLabels = listOf(
            "Legacy Consolidation",
            "Migration Audit",
            "Backup Snapshots",
            "Rollback",
            "Consolidation Preview",
            "Urdu"
        )
        removedLabels.forEach { label ->
            assertEquals(
                "Removed label '$label' must not appear in Admin Studio UI",
                0,
                composeTestRule.onAllNodes(hasText(label, substring = true, ignoreCase = true)).fetchSemanticsNodes().size
            )
        }
    }

    @Test
    fun centralizedConfigSecurityGuard_blocksSigningKeysAndServiceAccountsAndMasksSecrets() {
        // Tab 23 (Centralized Configs & Keys) is locked strictly to Authorized Single Admin
        assertTrue(AdminSessionManager.ADMIN_ONLY_TABS.contains(23))

        // Rejects Android Keystore (.jks)
        val keystoreReq = UpsertCentralizedConfigRequest(
            appId = "appsc_group2",
            appDisplayName = "APPSC Group 2",
            serviceCategory = ServiceConfigCategory.THIRD_PARTY,
            environment = ConfigEnvironment.PRODUCTION,
            providerName = "release-keystore.jks",
            secretValue = "store_password_123"
        )
        assertTrue(CentralizedConfigSecurityGuard.validateRequest(keystoreReq).isFailure)

        // Rejects Firebase Admin Service Account private key material
        val serviceAccountReq = UpsertCentralizedConfigRequest(
            appId = "appsc_group2",
            appDisplayName = "APPSC Group 2",
            serviceCategory = ServiceConfigCategory.FIREBASE,
            environment = ConfigEnvironment.PRODUCTION,
            providerName = "Firebase Admin",
            secretValue = """{"type": "service_account", "private_key": "-----BEGIN PRIVATE KEY-----"}"""
        )
        assertTrue(CentralizedConfigSecurityGuard.validateRequest(serviceAccountReq).isFailure)

        // Rejects secret fields stored inside plaintext configSettings map
        val plaintextSecretInMapReq = UpsertCentralizedConfigRequest(
            appId = "appsc_group2",
            appDisplayName = "APPSC Group 2",
            serviceCategory = ServiceConfigCategory.PAYMENT_GATEWAY,
            environment = ConfigEnvironment.PRODUCTION,
            providerName = "Razorpay",
            configSettings = mapOf("api_secret" to "rzp_live_secret_xyz")
        )
        assertTrue(CentralizedConfigSecurityGuard.validateRequest(plaintextSecretInMapReq).isFailure)

        // Accepts valid client API key / gateway public config with secret routed to backend secretValue
        val validReq = UpsertCentralizedConfigRequest(
            appId = "appsc_group2",
            appDisplayName = "APPSC Group 2",
            serviceCategory = ServiceConfigCategory.PAYMENT_GATEWAY,
            environment = ConfigEnvironment.PRODUCTION,
            providerName = "Razorpay",
            keyIdentifier = "rzp_live_key_id_1234",
            configSettings = mapOf("currency" to "INR"),
            secretValue = "live_gateway_webhook_9876"
        )
        assertTrue(CentralizedConfigSecurityGuard.validateRequest(validReq).isSuccess)

        val masked = CentralizedConfigSecurityGuard.maskLocalPreview("live_gateway_webhook_9876")
        assertTrue(masked.contains("••••"))
        assertFalse(masked.contains("gateway_webhook"))
    }

    @Test
    fun categoryFileManagerAndSynchronizedDeletion_isolateTargetBatchAndPreserveUnrelatedData() = runBlocking {
        // Batch A (Target for deletion) in Subject POLITY
        val targetQ1 = Question(
            id = "UPGRADE_Q_DEL_1",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            unitId = "U1",
            topicId = "T1",
            importBatchId = "batch_delete_me",
            source = "polity_batch_a.json",
            questionText = "Target Question 1",
            options = mapOf("A" to "A1", "B" to "B1"),
            correctOption = "A",
            languages = mapOf(
                "en" to LocalizedQuestionContent("Target Question 1", mapOf("A" to "A1"), isVerified = true, translationStatus = "APPROVED"),
                "te" to LocalizedQuestionContent("లక్ష్య ప్రశ్న 1", mapOf("A" to "ఎ1"), isVerified = true, translationStatus = "APPROVED")
            )
        )
        val targetQ2 = targetQ1.copy(
            id = "UPGRADE_Q_DEL_2",
            questionText = "Target Question 2",
            languages = mapOf(
                "en" to LocalizedQuestionContent("Target Question 2", mapOf("A" to "A1"), isVerified = true, translationStatus = "APPROVED"),
                "te" to LocalizedQuestionContent("లక్ష్య ప్రశ్న 2", mapOf("A" to "ఎ1"), isVerified = false, translationStatus = "PENDING")
            )
        )
        // Batch B (Unrelated) in same app & subject — MUST remain untouched
        val keepQ = Question(
            id = "UPGRADE_Q_KEEP_1",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            unitId = "U1",
            topicId = "T2",
            importBatchId = "batch_keep_me",
            source = "polity_batch_b.json",
            questionText = "Unrelated Question Keep",
            options = mapOf("A" to "KeepA", "B" to "KeepB"),
            correctOption = "A",
            languages = mapOf(
                "en" to LocalizedQuestionContent("Unrelated Question Keep", mapOf("A" to "KeepA"), isVerified = true, translationStatus = "APPROVED"),
                "te" to LocalizedQuestionContent("ఉంచవలసిన ప్రశ్న", mapOf("A" to "ఎ"), isVerified = true, translationStatus = "APPROVED")
            )
        )
        // Different app MCQ (SSC_MTS) — MUST remain untouched
        val otherAppQ = Question(
            id = "UPGRADE_Q_OTHER_APP",
            appId = "SSC_MTS",
            subjectId = "HIST",
            importBatchId = "batch_ssc",
            source = "ssc_history.json",
            questionText = "Other App Question",
            options = mapOf("A" to "Yes", "B" to "No"),
            correctOption = "A"
        )
        // Target CA URL with cached HTML/translation
        val caUrl = WebUrlContentModel(
            id = "upgrade_ca_url_1",
            appId = "APPSC_GROUP_2",
            title = "Budget Bulletin",
            url = "https://pib.gov.in/upgrade-budget",
            normalizedUrl = "https://pib.gov.in/upgrade-budget",
            publishedDate = "2026-12-08",
            isPublished = true,
            localizedTitles = mapOf("en" to "Budget Bulletin", "te" to "బడ్జెట్ బులెటిన్"),
            localizedContents = mapOf("en" to "Budget allocations were announced.", "te" to "బడ్జెట్ కేటాయింపులు ప్రకటించబడ్డాయి."),
            approvedLanguages = mapOf("en" to true, "te" to true),
            translationStatuses = mapOf("en" to "APPROVED", "te" to "APPROVED")
        )

        SampleData.questionsState.addAll(listOf(targetQ1, targetQ2, keepQ, otherAppQ))
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.add(0, caUrl)

        val index = ContentFileRegistryEngine.buildCategoryFileIndex("ALL")
        val targetRecord = index.firstOrNull {
            it.assetType == ManagedContentAssetType.JSON_PACKAGE && it.importBatchId == "batch_delete_me"
        }
        assertNotNull(targetRecord)
        // Deduplicated stats counted once per file: 2 total items, 1 approved MCQ, 1 pending
        assertEquals(2, targetRecord!!.stats.totalItems)
        assertEquals(1, targetRecord.stats.approvedMcqs)
        assertEquals(1, targetRecord.stats.pending)
        assertEquals(2, targetRecord.stats.successfullyTranslated)
        assertEquals(1, targetRecord.translatedDerivatives.size)

        // CA URL sits under Current Affairs -> 2026 -> December
        val caRecord = index.firstOrNull { it.linkedUrlId == "upgrade_ca_url_1" }
        assertNotNull(caRecord)
        assertTrue(caRecord!!.category.isCurrentAffairs)
        assertEquals("2026", caRecord.category.caYear)
        assertEquals("December", caRecord.category.caMonth)

        // Synchronized deletion on targetRecord
        val plan = ContentFileRegistryEngine.buildDeletionPlan(targetRecord)
        assertEquals(2, plan.associatedQuestionIds.size)
        assertEquals(1, plan.associatedTranslatedFileIds.size)

        val delResult = ContentFileRegistryEngine.performSynchronizedDelete(
            context = context,
            record = targetRecord,
            syncToCloud = false
        )
        assertEquals(2, delResult.removedQuestionCount)
        assertEquals(1, delResult.removedTranslationCount)

        // Deleted questions gone & tombstoned
        assertFalse(SampleData.questionsState.any { it.id == "UPGRADE_Q_DEL_1" || it.id == "UPGRADE_Q_DEL_2" })
        assertTrue(ContentFileRegistryEngine.isTombstoned("UPGRADE_Q_DEL_1", context))

        // Unrelated batch & other exam app & CA URL preserved intact
        assertTrue(SampleData.questionsState.any { it.id == "UPGRADE_Q_KEEP_1" })
        assertTrue(SampleData.questionsState.any { it.id == "UPGRADE_Q_OTHER_APP" })
        assertTrue(UniversalCurrentAffairsManager.currentAffairsWebUrlsState.any { it.id == "upgrade_ca_url_1" })
    }

    @Test
    fun culturalCarouselRepository_returnsSingletonPerAppIdAndMaintainsState() = runBlocking {
        assertTrue(
            "Default cultural carousel items must be empty (no auto-generated stock images)",
            com.example.model.CulturalCarouselItem.getDefaultCulturalItems().isEmpty()
        )

        val repoA1 = CulturalCarouselRepository.getInstance(context, "APPSC_GROUP_2")
        val repoA2 = CulturalCarouselRepository.getInstance(context, "APPSC_GROUP_2")
        val repoB = CulturalCarouselRepository.getInstance(context, "SSC_MTS")

        assertSame(repoA1, repoA2)
        assertNotSame(repoA1, repoB)

        // Seed legacy auto-generated slide + one enabled Admin slide + one disabled Admin slide into Room DB
        val db = com.example.db.AppDatabase.getInstance(context)
        val normalizedAppId = CulturalCarouselRepository.normalizeAppId("APPSC_GROUP_2")
        db.culturalCarouselDao().replaceItemsForApp(
            appId = normalizedAppId,
            items = listOf(
                com.example.db.CulturalCarouselEntity.fromDomainModel(
                    com.example.model.CulturalCarouselItem(
                        id = "taj-mahal-01",
                        title = "Taj Mahal, Agra",
                        imageUrl = "https://images.unsplash.com/photo-1564507592333-c60657eea523?q=80&w=1200&auto=format&fit=crop",
                        appId = normalizedAppId,
                        orderIndex = 1,
                        isEnabled = true
                    )
                ),
                com.example.db.CulturalCarouselEntity.fromDomainModel(
                    com.example.model.CulturalCarouselItem(
                        id = "admin-approved-1",
                        title = "APPSC Group-2 Orientation",
                        imageUrl = "https://cdn.appscprep.com/carousel/appsc_group2_hero.png",
                        appId = normalizedAppId,
                        orderIndex = 2,
                        isEnabled = true
                    )
                ),
                com.example.db.CulturalCarouselEntity.fromDomainModel(
                    com.example.model.CulturalCarouselItem(
                        id = "admin-disabled-2",
                        title = "Draft Slide",
                        imageUrl = "https://cdn.appscprep.com/carousel/appsc_group2_draft.png",
                        appId = normalizedAppId,
                        orderIndex = 3,
                        isEnabled = false
                    )
                )
            )
        )

        repoA1.loadLocalItems()

        // Auto-generated default must be purged from state and Room DB
        assertFalse(
            "Auto-generated default slide must be purged",
            repoA1.allItems.value.any { it.id == "taj-mahal-01" }
        )
        assertEquals(2, repoA1.allItems.value.size)

        // Enabled slides must strictly contain ONLY Admin-uploaded and Admin-enabled slides
        assertEquals(1, repoA1.enabledItems.value.size)
        assertEquals("admin-approved-1", repoA1.enabledItems.value.first().id)
        assertTrue(repoA1.enabledItems.value.all { it.isAdminApprovedForDisplay() })

        // When all remaining slides are disabled, enabledItems must be empty (no fallback to disabled or auto-generated slides)
        db.culturalCarouselDao().replaceItemsForApp(
            appId = normalizedAppId,
            items = listOf(
                com.example.db.CulturalCarouselEntity.fromDomainModel(
                    com.example.model.CulturalCarouselItem(
                        id = "admin-disabled-2",
                        title = "Draft Slide",
                        imageUrl = "https://cdn.appscprep.com/carousel/appsc_group2_draft.png",
                        appId = normalizedAppId,
                        orderIndex = 1,
                        isEnabled = false
                    )
                )
            )
        )
        repoA1.loadLocalItems()
        assertTrue("Disabled slides must not appear in enabledItems", repoA1.enabledItems.value.isEmpty())
    }
}
