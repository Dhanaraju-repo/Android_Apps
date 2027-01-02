package com.example.util

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CatalogPersistenceStore
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.toDomain
import com.example.db.toEntity
import com.example.model.CurrentAffair
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.TranslationVisibilityScope
import com.example.model.TranslationWorkflowStatus
import com.example.repository.toDomainQuestion
import com.example.repository.toEntity
import com.example.ui.screens.CurrentAffairsArticleDetailScreen
import com.example.ui.screens.ExternalArticleReaderScreen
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
@Config(sdk = [34])
class UrduTranslationWorkflowE2ETest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = null
        MultilingualExamManager.replaceUnifiedExams(null, MultilingualExamManager.defaultUnifiedExams())
        MultilingualExamManager.setActiveExam(context, "APPSC_GROUP_2")
        MultilingualExamManager.setSelectedLanguage(context, "en", "APPSC_GROUP_2")
        MultilingualExamManager.resetVisibilityConfigForTesting(context)
        SampleData.currentActiveAppId.value = "APPSC_GROUP_2"
    }

    @After
    fun tearDown() {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = null
        MultilingualExamManager.resetVisibilityConfigForTesting(context)
        SampleData.questionsState.removeAll { it.id.startsWith("E2E_2L_") }
        SampleData.currentAffairsState.removeAll { it.id.startsWith("e2e-2l-") }
    }

    @Test
    fun urduIsRetiredEverywhereAndValidTwoLanguageArticlesTranslateWithoutTruncation() = runBlocking {
        // Verify Urdu is completely blocked across policy, MCQ drafts, and article translation
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("ur"))
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("Urdu"))
        val blockedArticleOutcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
            title = "RBI Monetary Policy",
            summary = "Summary text.",
            content = "Body text.",
            targetLanguageCode = "ur"
        )
        assertFalse(blockedArticleOutcome.isSuccess)
        assertEquals(TranslationWorkflowStatus.FAILED, blockedArticleOutcome.status)

        // Deterministic translator producing authentic Telugu script for APPSC (State policy: en + te)
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { segment, targetLang ->
            assertEquals("te", targetLang)
            Result.success(
                when {
                    segment.contains("RBI Monetary Policy", ignoreCase = true) ->
                        "భారతీయ రిజర్వ్ బ్యాంక్ ద్రవ్య విధాన కమిటీ నిర్ణయం"
                    segment.contains("summary", ignoreCase = true) ->
                        "ద్రవ్యోల్బణాన్ని నియంత్రించేందుకు కేంద్ర బ్యాంకు పాలసీ రేటును యథాతథంగా ఉంచింది."
                    segment.contains("Policy Overview", ignoreCase = true) ->
                        "విధాన సమీక్ష"
                    segment.contains("Expert Note", ignoreCase = true) ->
                        "ఆర్థిక స్థిరత్వం జాతీయ వృద్ధికి పునాది."
                    segment.contains("Repo rate remains", ignoreCase = true) ->
                        "రెపో రేటు మారకుండా కొనసాగుతుంది."
                    else ->
                        "ఈ వివరణాత్మక పేరా గ్రామీణ మరియు పట్టణ బ్యాంకింగ్ రంగాలలో ద్రవ్య ప్రసరణ, ద్రవ్యోల్బణ ఒత్తిడి మరియు ప్రభుత్వ పెట్టుబడుల ప్రభావాన్ని స్పష్టంగా వివరిస్తుంది."
                }
            )
        }

        val longEnglishBody = buildString {
            appendLine("## Policy Overview")
            appendLine("> Expert Note: Balanced inflation supports long-term growth.")
            appendLine("- Repo rate remains unchanged at six percent.")
            repeat(8) { idx ->
                appendLine(
                    "Paragraph ${idx + 1}: Monetary transmission across rural and urban banking channels requires steady liquidity monitoring, transparent fiscal coordination, and resilient credit growth across agriculture and manufacturing sectors."
                )
            }
        }

        val externalArticle = ExternalArticleUtils.buildExternalArticleRecord(
            id = "e2e-2l-ext-1",
            appId = "APPSC_GROUP_2",
            title = "RBI Monetary Policy Committee Update",
            externalUrl = "https://www.rbi.org.in/scripts/monetary-policy.aspx",
            sourceWebsiteName = "RBI",
            category = "Economy",
            language = "English",
            month = "December",
            year = "2026",
            publishedDate = "2026-12-08",
            status = "PUBLISHED",
            summary = "Executive summary of monetary decisions."
        )
        assertEquals("", externalArticle.content)

        val extOutcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
            title = externalArticle.title,
            summary = externalArticle.summary,
            content = externalArticle.content,
            targetLanguageCode = "te"
        )
        assertTrue("External article translation must succeed: ${extOutcome.errorMessage}", extOutcome.isSuccess)
        assertEquals(TranslationWorkflowStatus.PENDING, extOutcome.status)
        assertEquals("", extOutcome.content)
        assertTrue(extOutcome.title.contains("రిజర్వ్ బ్యాంక్"))
        assertTrue(extOutcome.summary.contains("ద్రవ్యోల్బణాన్ని"))

        // Long internal article preserves headings, quotes, bullets, and all 8 paragraphs
        val longOutcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
            title = "RBI Monetary Policy Committee Update",
            summary = "Executive summary of fiscal strategy.",
            content = longEnglishBody,
            keyPoints = listOf("Repo rate remains unchanged."),
            targetLanguageCode = "te"
        )
        assertTrue("Long article translation must succeed: ${longOutcome.errorMessage}", longOutcome.isSuccess)
        val lines = longOutcome.content.lines().filter { it.isNotBlank() }
        assertTrue(lines.any { it.startsWith("## ") && it.contains("విధాన సమీక్ష") })
        assertTrue(lines.any { it.startsWith("> ") && it.contains("ఆర్థిక స్థిరత్వం") })
        assertTrue(lines.any { it.startsWith("- ") && it.contains("రెపో రేటు") })
        assertTrue("All long paragraphs must be preserved without truncation", lines.size >= 11)
        assertTrue(EducationalTranslationEngine.validateTranslationOutput("te", longOutcome.content, longEnglishBody).isValid)
    }

    @Test
    fun validationRejectsEmptyUntranslatedTruncatedAndWrongScriptOutputsAndSupportsRetry() = runBlocking {
        // Devanagari Hindi blocked when validating Telugu target
        val wrongScriptAttempt = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "te",
            translatedText = "भारत की राजधानी नई दिल्ली है।",
            sourceText = "What is the capital of India?"
        )
        assertFalse(wrongScriptAttempt.isValid)

        // Blank blocked
        assertFalse(EducationalTranslationEngine.validateTranslationOutput("hi", "   ", "Hello").isValid)

        // Untranslated English blocked
        assertFalse(
            EducationalTranslationEngine.validateTranslationOutput(
                "hi",
                "Monetary policy focuses on price stability",
                "Monetary policy focuses on price stability"
            ).isValid
        )

        // Truncated short content blocked
        val longSource = "Indian federalism balances union authority with state autonomy across legislative, administrative, and financial domains under the Constitution."
        val truncatedAttempt = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "hi",
            translatedText = "संविधान",
            sourceText = longSource
        )
        assertFalse(truncatedAttempt.isValid)

        // Simulated network failure yields FAILED status + error reason, then retry succeeds
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { _, _ ->
            Result.failure(RuntimeException("Simulated network timeout"))
        }
        val enOnly = LocalizedQuestionContent(
            question = "Explain the significance of the Green Revolution in Punjab.",
            options = mapOf(
                "A" to "Wheat yield increase",
                "B" to "Canal irrigation",
                "C" to "Fertilizer subsidy",
                "D" to "Grain procurement"
            ),
            explanation = "High-yielding varieties transformed food security across northern India.",
            isVerified = true
        )
        val failedContent = EducationalTranslationEngine.generateAutoTranslationCheckedAsync(enOnly, "hi")
        assertEquals(TranslationWorkflowStatus.FAILED.code, failedContent.translationStatus)
        assertFalse(failedContent.isVerified)
        assertTrue(failedContent.errorMessage.isNotBlank())

        // Retry with healthy Hindi translator (Central policy: en + hi)
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { src, _ ->
            Result.success(
                when {
                    src.contains("Green Revolution") -> "पंजाब में हरित क्रांति के महत्व की व्याख्या करें।"
                    src.contains("Wheat") -> "गेहूं के उत्पादन में वृद्धि"
                    src.contains("Canal") -> "नहर सिंचाई"
                    src.contains("Fertilizer") -> "उर्वरक सब्सिडी"
                    src.contains("Grain") -> "अनाज की खरीद"
                    else -> "उच्च उपज वाली किस्मों ने उत्तरी भारत में खाद्य सुरक्षा को मजबूत किया।"
                }
            )
        }
        val retriedContent = EducationalTranslationEngine.generateAutoTranslationCheckedAsync(enOnly, "hi")
        assertEquals(TranslationWorkflowStatus.PENDING.code, retriedContent.translationStatus)
        assertEquals("", retriedContent.errorMessage)
        assertFalse(retriedContent.isVerified)
        assertTrue(retriedContent.question.contains("हरित क्रांति"))
    }

    @Test
    fun adminWorkflowSupportsRejectEditApproveBulkApproveAndBlocksInvalidApproval() {
        val validDraftQ = Question(
            id = "E2E_2L_Q1",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            questionText = "What is the capital of India?",
            options = mapOf("A" to "New Delhi", "B" to "Mumbai", "C" to "Chennai", "D" to "Kolkata"),
            correctOption = "A",
            explanation = "New Delhi is the capital of India.",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "What is the capital of India?",
                    options = mapOf("A" to "New Delhi", "B" to "Mumbai", "C" to "Chennai", "D" to "Kolkata"),
                    explanation = "New Delhi is the capital of India.",
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                ),
                "te" to LocalizedQuestionContent(
                    question = "భారతదేశ రాజధాని ఏది?",
                    options = mapOf("A" to "న్యూఢిల్లీ", "B" to "ముంబై", "C" to "చెన్నై", "D" to "కోల్‌కతా"),
                    explanation = "న్యూఢిల్లీ భారతదేశ రాజధాని.",
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.PENDING.code
                )
            )
        )
        val corruptedQ = Question(
            id = "E2E_2L_Q2_BAD",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            questionText = "Who is the President of India?",
            options = mapOf("A" to "Head of State", "B" to "Speaker", "C" to "Governor", "D" to "Chief Justice"),
            correctOption = "A",
            explanation = "President is the Head of State.",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Who is the President of India?",
                    options = mapOf("A" to "Head of State", "B" to "Speaker", "C" to "Governor", "D" to "Chief Justice"),
                    explanation = "President is the Head of State.",
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                ),
                "te" to LocalizedQuestionContent(
                    question = "Who is the President of India?", // Untranslated English in Telugu slot
                    options = mapOf("A" to "Head of State", "B" to "Speaker", "C" to "Governor", "D" to "Chief Justice"),
                    explanation = "",
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.PENDING.code
                )
            )
        )

        SampleData.questionsState.addAll(listOf(validDraftQ, corruptedQ))

        // While PENDING, student resolution falls back to English
        val pendingStudentView = MultilingualExamManager.resolveLocalizedMcq(validDraftQ, "te", requireVerified = true)
        assertFalse(pendingStudentView.isExactLanguageMatch)
        assertEquals("What is the capital of India?", pendingStudentView.questionText)

        // Admin rejects Q1 with note
        val rejected = MultilingualExamManager.rejectTranslationForQuestion(
            questionId = "E2E_2L_Q1",
            languageCode = "te",
            rejectionReason = "Refine explanation phrasing"
        )!!
        assertEquals(TranslationWorkflowStatus.REJECTED, rejected.languages["te"]?.resolvedStatus())
        assertEquals("Refine explanation phrasing", rejected.languages["te"]?.resolvedRejectionReason)
        assertFalse(MultilingualExamManager.resolveLocalizedMcq(rejected, "te", requireVerified = true).isExactLanguageMatch)

        // Attempting to approve untranslated English Q2 must fail and mark FAILED
        val failedApproval = MultilingualExamManager.verifyTranslationForQuestion(
            questionId = "E2E_2L_Q2_BAD",
            languageCode = "te",
            verified = true
        )!!
        assertFalse(failedApproval.languages["te"]!!.isVerified)
        assertEquals(TranslationWorkflowStatus.FAILED, failedApproval.languages["te"]?.resolvedStatus())

        // Bulk approve Q1 + Q2: only Q1 is valid so count == 1, Q2 remains FAILED
        val editedQ1 = rejected.languages["te"]!!.copy(
            explanation = "న్యూఢిల్లీ భారత గణతంత్ర రాజధాని నగరం.",
            translationStatus = TranslationWorkflowStatus.PENDING.code,
            rejectionReason = ""
        )
        SampleData.updateQuestion(rejected.copy(languages = rejected.languages + ("te" to editedQ1)))

        val approvedCount = MultilingualExamManager.batchVerifyTranslations(
            questionIds = listOf("E2E_2L_Q1", "E2E_2L_Q2_BAD"),
            languageCode = "te"
        )
        assertEquals(1, approvedCount)

        val approvedQ1 = SampleData.questionsState.first { it.id == "E2E_2L_Q1" }
        assertTrue(approvedQ1.languages["te"]!!.isVerified)
        assertEquals(TranslationWorkflowStatus.APPROVED, approvedQ1.languages["te"]?.resolvedStatus())

        val studentTeView = MultilingualExamManager.resolveLocalizedMcq(approvedQ1, "te", requireVerified = true)
        assertTrue(studentTeView.isExactLanguageMatch)
        assertEquals("te", studentTeView.resolvedLanguageCode)
        assertEquals("భారతదేశ రాజధాని ఏది?", studentTeView.questionText)
    }

    @Test
    fun roomMigrationDaoAndDiskPersistencePreserveTranslationsAndStatusesWithoutDataLoss() = runBlocking {
        // 1. Verify MIGRATION_18_19 upgrades legacy schema without data loss
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(18) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS question_bank (
                                id TEXT NOT NULL PRIMARY KEY,
                                appId TEXT NOT NULL,
                                subjectId TEXT NOT NULL,
                                unitId TEXT NOT NULL,
                                topicId TEXT NOT NULL,
                                setName TEXT NOT NULL,
                                questionText TEXT NOT NULL,
                                optionsJson TEXT NOT NULL,
                                correctOption TEXT NOT NULL,
                                explanation TEXT NOT NULL,
                                year TEXT NOT NULL,
                                difficulty TEXT NOT NULL,
                                questionHighlightsJson TEXT NOT NULL,
                                explanationHighlightsJson TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS current_affairs (
                                id TEXT NOT NULL PRIMARY KEY,
                                appId TEXT NOT NULL,
                                title TEXT NOT NULL,
                                category TEXT NOT NULL,
                                content TEXT NOT NULL,
                                month TEXT NOT NULL,
                                publishedDate TEXT NOT NULL,
                                imageUrl TEXT,
                                sourceUrl TEXT,
                                attachmentsJson TEXT NOT NULL,
                                tagsJson TEXT NOT NULL,
                                readTimeMinutes INTEGER NOT NULL,
                                isFeatured INTEGER NOT NULL,
                                authorName TEXT NOT NULL,
                                status TEXT NOT NULL,
                                explanation TEXT
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        AppDatabase.MIGRATION_18_19.migrate(rawDb)
        rawDb.query("PRAGMA table_info(current_affairs)").use { cursor ->
            val cols = mutableSetOf<String>()
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                cols.add(cursor.getString(nameIdx))
            }
            assertTrue(cols.contains("localizedTitles"))
            assertTrue(cols.contains("translationStatuses"))
            assertTrue(cols.contains("translationErrors"))
            assertTrue(cols.contains("translationRejectionNotes"))
        }
        helper.close()

        // 2. Room DAO round-trip + CatalogPersistenceStore round-trip (Hindi & Telugu preserved)
        val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val q = Question(
                id = "E2E_2L_ROOM_Q",
                appId = "SSC_MTS",
                subjectId = "ECONOMY",
                questionText = "What is Repo Rate?",
                options = mapOf("A" to "Policy lending rate", "B" to "Tax rate", "C" to "Import tariff", "D" to "Fiscal deficit"),
                correctOption = "A",
                explanation = "Rate at which RBI lends short-term funds to banks.",
                isVerified = true,
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "What is Repo Rate?",
                        options = mapOf("A" to "Policy lending rate", "B" to "Tax rate", "C" to "Import tariff", "D" to "Fiscal deficit"),
                        explanation = "Rate at which RBI lends short-term funds to banks.",
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code
                    ),
                    "hi" to LocalizedQuestionContent(
                        question = "रेपो दर क्या है?",
                        options = mapOf("A" to "नीतिगत ऋण दर", "B" to "कर की दर", "C" to "आयात शुल्क", "D" to "राजकोषीय घाटा"),
                        explanation = "वह दर जिस पर आरबीआई बैंकों को अल्पकालिक ऋण देता है।",
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code
                    )
                )
            )
            memDb.questionDao().insertQuestions(listOf(q.toEntity("SSC_MTS")))
            val reloadedQ = memDb.questionDao().getAllQuestionsDirect("SSC_MTS")
                .first { it.id == "E2E_2L_ROOM_Q" }
                .toDomainQuestion()
            assertEquals("रेपो दर क्या है?", reloadedQ.languages["hi"]?.question)
            assertEquals(TranslationWorkflowStatus.APPROVED, reloadedQ.languages["hi"]?.resolvedStatus())

            val ca = CurrentAffair(
                id = "e2e-2l-room-ca",
                appId = "APPSC_GROUP_2",
                title = "Clean Energy Grid",
                summary = "Solar corridor approved.",
                content = "A solar energy corridor was approved.",
                explanation = "Supports cleaner regional development.",
                articleType = "EXTERNAL",
                externalUrl = "https://pib.gov.in/clean-energy",
                normalizedExternalUrl = "https://pib.gov.in/clean-energy",
                sourceWebsiteName = "PIB",
                month = "December",
                year = "2026",
                publishedDate = "2026-12-08",
                status = "PUBLISHED",
                localizedTitles = mapOf("en" to "Clean Energy Grid", "te" to "క్లీన్ ఎనర్జీ గ్రిడ్"),
                localizedSummaries = mapOf("en" to "Solar corridor approved.", "te" to "సోలార్ కారిడార్‌కు ఆమోదం లభించింది."),
                localizedContents = mapOf(
                    "en" to "A solar energy corridor was approved.",
                    "te" to "సౌర శక్తి కారిడార్‌కు ఆమోదం లభించింది."
                ),
                localizedExplanations = mapOf(
                    "en" to "Supports cleaner regional development.",
                    "te" to "శుభ్రమైన ప్రాంతీయ అభివృద్ధికి మద్దతు ఇస్తుంది."
                ),
                approvedLanguages = mapOf("en" to true, "te" to true),
                translationStatuses = mapOf("en" to "APPROVED", "te" to "APPROVED")
            )
            memDb.currentAffairsDao().insertCurrentAffairs(listOf(ca.toEntity()))
            val reloadedCa = memDb.currentAffairsDao().getCurrentAffairById("e2e-2l-room-ca")!!.toDomain()
            assertEquals("క్లీన్ ఎనర్జీ గ్రిడ్", reloadedCa.localizedTitles["te"])
            assertEquals("సోలార్ కారిడార్‌కు ఆమోదం లభించింది.", reloadedCa.localizedSummaries["te"])
            assertEquals("శుభ్రమైన ప్రాంతీయ అభివృద్ధికి మద్దతు ఇస్తుంది.", reloadedCa.localizedExplanations["te"])
            assertEquals(TranslationWorkflowStatus.APPROVED, reloadedCa.resolvedTranslationStatus("te"))

            CatalogPersistenceStore.saveCurrentAffairsArticles(context, listOf(ca))
            val diskLoaded = CatalogPersistenceStore.loadCurrentAffairsArticles(context).first { it.id == "e2e-2l-room-ca" }
            assertEquals("క్లీన్ ఎనర్జీ గ్రిడ్", diskLoaded.localizedTitles["te"])
            assertEquals("శుభ్రమైన ప్రాంతీయ అభివృద్ధికి మద్దతు ఇస్తుంది.", diskLoaded.localizedExplanations["te"])
            assertTrue(diskLoaded.isTranslationApproved("te"))
        } finally {
            memDb.close()
        }
    }

    @Test
    fun composeStudentReadersRenderApprovedRegionalLanguageInTwoLanguageMode() {
        val approvedExternalArticle = ExternalArticleUtils.buildExternalArticleRecord(
            id = "e2e-2l-ui-ext",
            appId = "APPSC_GROUP_2",
            title = "National Quantum Mission",
            externalUrl = "https://dst.gov.in/quantum-mission",
            sourceWebsiteName = "DST",
            category = "Science",
            language = "English",
            month = "December",
            year = "2026",
            publishedDate = "2026-12-09",
            status = "PUBLISHED",
            summary = "Quantum computing roadmap.",
            content = "The mission establishes a roadmap for quantum computing.",
            localizedContents = mapOf(
                "en" to "The mission establishes a roadmap for quantum computing.",
                "te" to "ఈ మిషన్ క్వాంటం కంప్యూటింగ్ కోసం మార్గదర్శకాన్ని ఏర్పాటు చేస్తుంది."
            ),
            localizedTitles = mapOf(
                "en" to "National Quantum Mission",
                "te" to "జాతీయ క్వాంటం మిషన్",
                "ur" to "قومی کوانٹم مشن"
            ),
            localizedSummaries = mapOf(
                "en" to "Quantum computing roadmap.",
                "te" to "క్వాంటం కంప్యూటింగ్ మార్గదర్శి.",
                "ur" to "کوانٹم کمپیوٹنگ کا روڈ میپ۔"
            ),
            approvedLanguages = mapOf("en" to true, "te" to true, "ur" to true)
        ).copy(
            translationStatuses = mapOf("en" to "APPROVED", "te" to "APPROVED")
        )

        composeTestRule.setContent {
            ExternalArticleReaderScreen(
                article = approvedExternalArticle,
                onBack = {},
                onHome = {}
            )
        }

        // Initially shows English
        composeTestRule.onNodeWithTag("ca_external_article_title")
            .assertIsDisplayed()
            .assertTextEquals("National Quantum Mission")

        // Retired Urdu switcher chip is NEVER shown
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("lang_switch_ur")).fetchSemanticsNodes().size)

        // Tap Telugu switcher chip
        composeTestRule.onNodeWithTag("lang_switch_te").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ca_external_article_title")
            .assertIsDisplayed()
            .assertTextEquals("జాతీయ క్వాంటం మిషన్")
        composeTestRule.onNodeWithText("క్వాంటం కంప్యూటింగ్ మార్గదర్శి.").assertIsDisplayed()
    }

    @Test
    fun composeInternalArticleDetailRendersMotherTongueAndRespectsAdminVisibilityControls() {
        val article = CurrentAffair(
            id = "e2e-2l-ui-int",
            appId = "APPSC_GROUP_2",
            title = "Constitutional Amendments",
            summary = "Key parliamentary reforms.",
            content = "## Key Clause\n- Fundamental rights protection strengthened.",
            articleType = "INTERNAL",
            month = "December",
            year = "2026",
            publishedDate = "2026-12-09",
            status = "PUBLISHED",
            localizedTitles = mapOf("en" to "Constitutional Amendments", "te" to "రాజ్యాంగ సవరణలు"),
            localizedSummaries = mapOf("en" to "Key parliamentary reforms.", "te" to "కీలక పార్లమెంటరీ సంస్కరణలు."),
            localizedContents = mapOf(
                "en" to "## Key Clause\n- Fundamental rights protection strengthened.",
                "te" to "## ప్రధాన అంశం\n- ప్రాథమిక హక్కుల రక్షణ బలోపేతం చేయబడింది."
            ),
            approvedLanguages = mapOf("en" to true, "te" to true),
            translationStatuses = mapOf("en" to "APPROVED", "te" to "APPROVED")
        )

        composeTestRule.setContent {
            CurrentAffairsArticleDetailScreen(
                article = article,
                onBack = {},
                onHome = {},
                onOpenAttachmentPdf = { _, _ -> }
            )
        }

        composeTestRule.onNodeWithTag("lang_switch_te").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_article_detail_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("రాజ్యాంగ సవరణలు").assertIsDisplayed()

        // Admin hides Telugu strictly for Individual App ("APPSC_GROUP_2")
        MultilingualExamManager.setLanguageVisibility(
            context = context,
            scope = TranslationVisibilityScope.INDIVIDUAL_APP,
            appIds = listOf("APPSC_GROUP_2"),
            languageCode = "te",
            visible = false
        )
        composeTestRule.waitForIdle()

        // Student chip for Telugu disappears and reader falls back to English
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("lang_switch_te")).fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("Constitutional Amendments").assertIsDisplayed()
    }

    @Test
    fun translationVisibilityControlsWorkAcrossIndividualSelectedAndAllAppsInTwoLanguageMode() {
        val appA = "APPSC_GROUP_2"
        val appB = "TSPSC_GROUP_2"
        val appC = "AP_DSC"

        val articleA = CurrentAffair(
            id = "e2e-2l-vis-a",
            appId = appA,
            title = "Water Treaty",
            summary = "Basin sharing framework.",
            content = "",
            articleType = "EXTERNAL",
            externalUrl = "https://jalshakti-dowr.gov.in/treaty",
            localizedContents = mapOf("te" to "నదీ పరీవాహక ప్రాంతాల భాగస్వామ్యానికి ఇది ఒక రూపకల్పన."),
            approvedLanguages = mapOf("en" to true, "te" to true),
            localizedTitles = mapOf("en" to "Water Treaty", "te" to "జల ఒప్పందం"),
            translationStatuses = mapOf("en" to "APPROVED", "te" to "APPROVED")
        )
        val mcqA = Question(
            id = "E2E_2L_VIS_MCQ_A",
            appId = appA,
            subjectId = "GEO",
            questionText = "Origin of Krishna River?",
            options = mapOf("A" to "Mahabaleshwar", "B" to "Trimbak", "C" to "Amarkantak", "D" to "Coorg"),
            correctOption = "A",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent("Origin of Krishna River?", mapOf("A" to "Mahabaleshwar"), isVerified = true),
                "te" to LocalizedQuestionContent("కృష్ణా నది ఎక్కడ పుడుతుంది?", mapOf("A" to "మహాబలేశ్వర్"), isVerified = true, translationStatus = "APPROVED")
            )
        )

        // 1. Individual App: Hide Telugu ONLY for appA
        MultilingualExamManager.setLanguageVisibility(
            context = context,
            scope = TranslationVisibilityScope.INDIVIDUAL_APP,
            appIds = listOf(appA),
            languageCode = "te",
            visible = false
        )
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appA, "te"))
        assertTrue(MultilingualExamManager.isLanguageVisibleForStudent(appB, "te"))
        assertEquals("en", articleA.resolveStudentLanguageCode("te", appIdOverride = appA))
        assertEquals("te", articleA.resolveStudentLanguageCode("te", appIdOverride = appB))
        assertEquals("en", MultilingualExamManager.resolveLocalizedMcq(mcqA, "te", bypassVisibilityCheck = false).resolvedLanguageCode)
        // Admin bypass always sees Telugu
        assertEquals("te", MultilingualExamManager.resolveLocalizedMcq(mcqA, "te", bypassVisibilityCheck = true).resolvedLanguageCode)
        assertEquals(listOf("en"), MultilingualExamManager.getReaderLanguagesForExam(appA, respectStudentVisibility = true).map { it.code })
        assertEquals(listOf("en", "te"), MultilingualExamManager.getReaderLanguagesForExam(appA, respectStudentVisibility = false).map { it.code })

        // 2. Selected Apps: Hide Telugu for appA & appB, leave appC untouched
        MultilingualExamManager.resetVisibilityConfigForTesting(context)
        MultilingualExamManager.setLanguageVisibility(
            context = context,
            scope = TranslationVisibilityScope.SELECTED_APPS,
            appIds = listOf(appA, appB),
            languageCode = "te",
            visible = false
        )
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appA, "te"))
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appB, "te"))
        assertTrue(MultilingualExamManager.isLanguageVisibleForStudent(appC, "te"))

        // 3. All Apps: Hide all non-English translations globally
        MultilingualExamManager.setAllTranslationsVisibility(
            context = context,
            scope = TranslationVisibilityScope.ALL_APPS,
            appIds = emptyList(),
            visible = false
        )
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appA, "te"))
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appB, "te"))
        assertFalse(MultilingualExamManager.isLanguageVisibleForStudent(appC, "te"))
        assertTrue(MultilingualExamManager.isLanguageVisibleForStudent(appC, "en"))
        assertEquals(listOf("en"), MultilingualExamManager.getReaderLanguagesForExam(appC, respectStudentVisibility = true).map { it.code })

        // Re-enable All Apps restores 2-language visibility
        MultilingualExamManager.setAllTranslationsVisibility(
            context = context,
            scope = TranslationVisibilityScope.ALL_APPS,
            appIds = emptyList(),
            visible = true
        )
        assertTrue(MultilingualExamManager.isLanguageVisibleForStudent(appC, "te"))
        assertTrue(MultilingualExamManager.isLanguageVisibleForStudent(appA, "te"))
    }
}
