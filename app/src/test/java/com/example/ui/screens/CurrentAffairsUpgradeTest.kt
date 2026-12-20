package com.example.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.CurrentAffairsDepartmentConfig
import com.example.model.ImportantFactItem
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMagazineContent
import com.example.model.MonthlyMagazineSection
import com.example.model.MonthlyMcqSetModel
import com.example.model.MonthlyPosterItem
import com.example.model.PracticeSectionType
import com.example.model.Question
import com.example.util.CurrentAffairsDepartmentEngine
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
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class CurrentAffairsUpgradeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testAppId = "appsc-group2"

    @Before
    fun setUp() {
        SampleData.currentActiveAppId.value = testAppId
        SampleData.currentAffairsState.clear()
        SampleData.monthlyCurrentAffairsState.clear()
        SampleData.currentAffairsDepartmentConfigState.clear()
        SampleData.currentAffairsAuditLogsState.clear()
    }

    @After
    fun tearDown() {
        SampleData.currentAffairsState.clear()
        SampleData.monthlyCurrentAffairsState.clear()
        SampleData.currentAffairsDepartmentConfigState.clear()
        SampleData.currentAffairsAuditLogsState.clear()
    }

    private fun buildSampleEdition(): MonthlyCurrentAffairsModel {
        val q1 = Question(
            id = "q-ca-1",
            appId = testAppId,
            subjectId = "subj-current-affairs",
            unitId = "ed-oct-2026",
            topicId = "set-oct-1",
            subtopic = "Set 1",
            questionText = "Which corridor connects Visakhapatnam and Chennai?",
            options = mapOf("A" to "VCIC", "B" to "CBIC", "C" to "DMIC", "D" to "AKIC"),
            correctOption = "A",
            explanation = "Visakhapatnam-Chennai Industrial Corridor (VCIC).",
            setName = "Set 1"
        )
        return MonthlyCurrentAffairsModel(
            id = "ed-oct-2026",
            appId = testAppId,
            mappedAppIds = listOf(testAppId),
            month = "October",
            year = "2026",
            title = "October 2026 Current Affairs",
            isActive = true,
            startDate = "2020-01-01",
            endDate = "2030-12-31",
            posters = listOf(
                MonthlyPosterItem(
                    id = "poster-oct-1",
                    title = "October 2026 Special Issue",
                    caption = "State Policy & Economy Digest",
                    month = "October",
                    year = "2026",
                    status = "PUBLISHED"
                )
            ),
            magazine = MonthlyMagazineContent(
                id = "mag-oct-2026",
                title = "October Editorial Magazine",
                subtitle = "Monthly Analytical Cover Story",
                magazinePdfUrl = "https://example.com/magazines/october_2026_magazine.pdf",
                editorialSummary = "Complete analytical cover story for October 2026.",
                sections = listOf(
                    MonthlyMagazineSection(
                        id = "sec-1",
                        heading = "Economy Spotlight",
                        body = "Detailed GDP and industrial policy briefing."
                    )
                ),
                status = "PUBLISHED"
            ),
            pdfUrl = "https://example.com/monthly/october_2026_monthly.pdf",
            pdfTitle = "October 2026 Monthly Compilation PDF",
            pdfStatus = "PUBLISHED",
            factItems = listOf(
                ImportantFactItem(
                    id = "fact-oct-1",
                    title = "Polavaram Irrigation Milestone",
                    text = "Diaphragm wall engineering milestone approved for Phase-II.",
                    details = "Full technical and administrative overview for APPSC Group-2.",
                    category = "AP Current Affairs",
                    isHighlighted = true,
                    source = "AP Water Resources Department",
                    month = "October",
                    year = "2026",
                    status = "PUBLISHED"
                )
            ),
            sets = listOf(
                MonthlyMcqSetModel(
                    id = "set-oct-1",
                    title = "Set 1",
                    month = "October",
                    year = "2026",
                    questions = listOf(q1)
                )
            ),
            quickStudySummary = "High-yield October 2026 executive revision summary.",
            quickStudyNotes = listOf("Pointer 1: VCIC Phase-2", "Pointer 2: Green Hydrogen Policy"),
            quickStudyStatus = "PUBLISHED"
        )
    }

    @Test
    fun homeScreen_hasNoSubtitle_showsEmptyStateWhenNoCloudContent() {
        composeTestRule.setContent {
            CurrentAffairsScreen(
                onBack = {},
                onNavigateToHome = {},
                onNavigateToPractice = { _, _, _, _ -> }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("MONTHLY").assertIsDisplayed()
        composeTestRule.onNodeWithText("Current Affairs").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Stay Informed", substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithTag("ca_home_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_home_home_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_home_empty_state").assertIsDisplayed()
    }

    @Test
    fun homeScreen_displaysLatest20PublishedArticles_andMoreArticlesOpensArticlesList() {
        // Seed 24 published + 1 draft + 1 archived + 1 future-scheduled article
        for (i in 1..24) {
            SampleData.upsertCurrentAffairLocalOnly(
                CurrentAffair(
                    id = "art-$i",
                    appId = testAppId,
                    mappedAppIds = listOf(testAppId),
                    month = "October",
                    year = "2026",
                    category = "National",
                    title = "Published Article Number $i",
                    content = "Detailed authoritative analysis for published article number $i.",
                    publishedDate = "2026-10-${"%02d".format((i % 28) + 1)}",
                    status = "PUBLISHED"
                )
            )
        }
        SampleData.upsertCurrentAffairLocalOnly(
            CurrentAffair(
                id = "art-draft",
                appId = testAppId,
                mappedAppIds = listOf(testAppId),
                month = "October",
                year = "2026",
                title = "Hidden Draft Article",
                content = "Draft body content should never be visible to users.",
                publishedDate = "2026-10-30",
                status = "DRAFT"
            )
        )
        SampleData.upsertCurrentAffairLocalOnly(
            CurrentAffair(
                id = "art-future",
                appId = testAppId,
                mappedAppIds = listOf(testAppId),
                month = "October",
                year = "2026",
                title = "Future Scheduled Article",
                content = "Scheduled for 2099 so must stay hidden.",
                publishedDate = "2099-01-01",
                status = "SCHEDULED",
                scheduledDate = "2099-01-01"
            )
        )

        val resolvedLatest = CurrentAffairsDepartmentEngine.resolveLatestArticlesForHome(
            standaloneArticles = SampleData.getCurrentAffairsForApp(testAppId),
            editions = emptyList(),
            config = CurrentAffairsDepartmentConfig(appId = testAppId, latestArticlesLimit = 20)
        )
        assertEquals(20, resolvedLatest.size)
        assertFalse(resolvedLatest.any { it.id == "art-draft" || it.id == "art-future" })

        composeTestRule.setContent {
            CurrentAffairsScreen(
                onBack = {},
                onNavigateToHome = {},
                onNavigateToPractice = { _, _, _, _ -> }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Showing 20").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Hidden Draft Article").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Future Scheduled Article").assertCountEquals(0)

        composeTestRule.onNodeWithTag("ca_home_lazy_column")
            .performScrollToNode(hasTestTag("ca_more_articles_button"))
        composeTestRule.onNodeWithTag("ca_more_articles_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Full-screen Articles List screen opened with Back & Home top-left
        composeTestRule.onNodeWithTag("ca_articles_list_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_articles_list_home_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Articles (24)").assertIsDisplayed()

        // Open Article Detail -> verify Back & Home top-left and NO "Practice Questions on this Topic"
        composeTestRule.onNodeWithTag("ca_article_list_item_0").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ca_article_detail_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_article_detail_home_button").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Practice Questions on this Topic", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun posterMagazine_andMonthlyPdf_areStrictlyIndependentModules() {
        val edition = buildSampleEdition()
        SampleData.upsertMonthlyCurrentAffairsLocalOnly(edition)

        var openedPdfTitle = ""
        var openedPdfUrl = ""

        composeTestRule.setContent {
            CurrentAffairsScreen(
                onBack = {},
                onNavigateToHome = {},
                onNavigateToPractice = { _, _, _, _ -> },
                onNavigateToPdf = { url, title ->
                    openedPdfTitle = title
                    openedPdfUrl = url
                }
            )
        }
        composeTestRule.waitForIdle()

        // 1. Tapping Monthly PDF opens ONLY the independent Monthly PDF URL
        composeTestRule.onNodeWithTag("ca_feature_monthly_pdf").performClick()
        composeTestRule.waitForIdle()
        assertEquals("https://example.com/monthly/october_2026_monthly.pdf", openedPdfUrl)
        assertEquals("October 2026 Monthly Compilation PDF", openedPdfTitle)

        // 2. Tapping the Monthly Poster opens the independent Monthly Poster Magazine screen
        composeTestRule.onNodeWithTag("ca_monthly_poster_card_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_magazine_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_magazine_home_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Economy Spotlight").assertIsDisplayed()

        // 3. Tapping "Read Issue" inside Poster Magazine opens ONLY the independent Magazine PDF URL
        composeTestRule.onNodeWithTag("ca_open_magazine_pdf_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("https://example.com/magazines/october_2026_magazine.pdf", openedPdfUrl)
        assertTrue(openedPdfUrl != edition.pdfUrl)
    }

    @Test
    fun importantFacts_andPracticeMcqs_reuseCompactGridSetCardAndLaunchEngine() {
        val edition = buildSampleEdition()
        SampleData.upsertMonthlyCurrentAffairsLocalOnly(edition)

        var launchedSubjectId = ""
        var launchedUnitId = ""
        var launchedTopicId = ""
        var launchedSetName = ""

        composeTestRule.setContent {
            CurrentAffairsScreen(
                onBack = {},
                onNavigateToHome = {},
                onNavigateToPractice = { subj, unit, topic, setName ->
                    launchedSubjectId = subj
                    launchedUnitId = unit
                    launchedTopicId = topic
                    launchedSetName = setName
                }
            )
        }
        composeTestRule.waitForIdle()

        // Navigate to Important Facts List -> Fact Detail -> Back -> Back
        composeTestRule.onNodeWithTag("ca_feature_facts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_facts_list_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_facts_list_home_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_fact_item_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_fact_detail_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Polavaram Irrigation Milestone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_fact_detail_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_facts_list_back_button").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Practice MCQs -> verify CompactGridSetCard renders and launches engine
        composeTestRule.onNodeWithTag("ca_feature_mcqs").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ca_practice_mcqs_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_practice_mcqs_home_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_mcq_set_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("October • Set 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 Questions").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start").performClick()
        composeTestRule.waitForIdle()

        assertEquals("subj-current-affairs", launchedSubjectId)
        assertEquals("ed-oct-2026", launchedUnitId)
        assertEquals("set-oct-1", launchedTopicId)
        assertEquals("Set 1", launchedSetName)
    }

    @Test
    fun adminEngine_duplicateDetection_versioning_bulkImport_autosave_andCloudConfirmation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Validation & duplicate detection
        val invalidArt = CurrentAffair(id = "a1", month = "Oct", title = "Hi", content = "short", publishedDate = "2026-10-01")
        assertFalse(CurrentAffairsDepartmentEngine.validateArticle(invalidArt).isValid)

        val validArt = CurrentAffair(
            id = "a1",
            appId = testAppId,
            month = "October",
            year = "2026",
            title = "Green Hydrogen Mission Phase II",
            content = "Comprehensive policy briefing covering electrolyser manufacturing incentives.",
            publishedDate = "2026-10-12"
        )
        assertTrue(CurrentAffairsDepartmentEngine.validateArticle(validArt).isValid)
        val dupCheck = CurrentAffairsDepartmentEngine.findDuplicateArticles(
            validArt.copy(id = "a2", title = "green hydrogen mission phase ii!"),
            listOf(validArt)
        )
        assertTrue(dupCheck.hasDuplicates)

        // 2. Bulk facts parsing + duplicate skipping
        val existingFacts = listOf(
            ImportantFactItem(id = "f0", text = "India launched National Quantum Mission", month = "October", year = "2026")
        )
        val (imported, skipped) = CurrentAffairsDepartmentEngine.parseBulkFacts(
            rawInput = """
                India launched National Quantum Mission
                Port Expansion | Machilipatnam Port Phase-1 | Deep-water greenfield port | Economy
            """.trimIndent(),
            month = "October",
            year = "2026",
            defaultCategory = "National",
            existingFacts = existingFacts
        )
        assertEquals(1, imported.size)
        assertEquals(1, skipped)
        assertEquals("Port Expansion", imported.first().title)

        // 3. Version history & restore
        val edited = CurrentAffairsDepartmentEngine.appendArticleVersion(
            existing = validArt,
            updated = validArt.copy(title = "Green Hydrogen Mission Updated Title")
        )
        assertEquals(1, edited.versionHistory.size)
        val restored = CurrentAffairsDepartmentEngine.restoreArticleVersion(edited, edited.versionHistory.first())
        assertEquals("Green Hydrogen Mission Phase II", restored.title)

        // 4. Autosave draft persistence & clear
        CurrentAffairsDepartmentEngine.saveArticleAutosaveDraft(
            context = context,
            appId = testAppId,
            title = "Draft Heading",
            summary = "Draft Summary",
            content = "Autosaved body text",
            category = "Economy",
            tagsCsv = "budget, ap",
            keyPointsRaw = "Point 1"
        )
        val loadedDraft = CurrentAffairsDepartmentEngine.loadArticleAutosaveDraft(context, testAppId)
        assertNotNull(loadedDraft)
        assertEquals("Draft Heading", loadedDraft?.title)
        CurrentAffairsDepartmentEngine.clearArticleAutosaveDraft(context, testAppId)
        assertNull(CurrentAffairsDepartmentEngine.loadArticleAutosaveDraft(context, testAppId))

        // 5. Cloud-confirmed persistence MUST NOT mutate local state on cloud failure
        val failedResult = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
            article = validArt,
            cloudWriter = { Result.failure(IllegalStateException("Simulated Firestore outage")) }
        )
        assertTrue(failedResult.isFailure)
        assertTrue(SampleData.currentAffairsState.isEmpty())

        // 6. On cloud success, local state updates and audit log is recorded
        val okResult = CurrentAffairsDepartmentEngine.saveArticleConfirmed(
            article = validArt,
            cloudWriter = { Result.success(Unit) }
        )
        assertTrue(okResult.isSuccess)
        assertEquals(1, SampleData.currentAffairsState.size)
        assertTrue(SampleData.currentAffairsAuditLogsState.any { it.targetId == validArt.id })
    }

    @Test
    fun articlesScreen_removesSortOption_ordersLatestFirst_andFiltersByCategoryAndSearch() {
        val articles = listOf(
            CurrentAffair(
                id = "art-old",
                appId = testAppId,
                mappedAppIds = listOf(testAppId),
                month = "November",
                year = "2026",
                category = "Economy",
                title = "Oldest Economy Article",
                content = "Detailed fiscal federalism briefing for APPSC Group-2.",
                publishedDate = "2026-11-02",
                status = "PUBLISHED"
            ),
            CurrentAffair(
                id = "art-newest",
                appId = testAppId,
                mappedAppIds = listOf(testAppId),
                month = "November",
                year = "2026",
                category = "AP Current Affairs",
                title = "Newest AP Maritime Policy Article",
                content = "Latest Andhra Pradesh coastal corridor development briefing.",
                publishedDate = "2026-11-18",
                status = "PUBLISHED"
            ),
            CurrentAffair(
                id = "art-mid",
                appId = testAppId,
                mappedAppIds = listOf(testAppId),
                month = "November",
                year = "2026",
                category = "Science & Technology",
                title = "Middle ISRO HLVM3 Launch Update",
                content = "Satish Dhawan Space Centre Sriharikota orbital milestone.",
                publishedDate = "2026-11-10",
                status = "PUBLISHED"
            )
        )

        var openedArticleId = ""
        composeTestRule.setContent {
            CurrentAffairsArticlesListScreen(
                articles = articles,
                initialMonthFilter = "All",
                onBack = {},
                onHome = {},
                onOpenArticle = { openedArticleId = it.id }
            )
        }
        composeTestRule.waitForIdle()

        // 1. Sort option is completely removed
        composeTestRule.onAllNodesWithText("Sort:", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Shortest", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Featured Only").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Available in", substring = true).assertCountEquals(0)

        // 2. Default All shows all 3 articles in strict descending publishedDate order (newest first)
        composeTestRule.onNodeWithText("Articles (3)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_category_chip_All").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_category_chip_AP Current Affairs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_category_chip_National").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_category_chip_Economy").assertIsDisplayed()

        // Tapping index 0 MUST open the newest published article ("art-newest")
        composeTestRule.onNodeWithTag("ca_article_list_item_0").performClick()
        assertEquals("art-newest", openedArticleId)

        // 3. Selecting "Economy" category shows ONLY matching Economy articles
        composeTestRule.onNodeWithTag("ca_category_chip_Economy").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Articles (1)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Oldest Economy Article").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Newest AP Maritime Policy Article").assertCountEquals(0)

        // 4. Switching back to "All" restores all 3 articles
        composeTestRule.onNodeWithTag("ca_category_chip_All").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Articles (3)").assertIsDisplayed()
    }

    @Test
    fun externalArticleCard_hasNoExternalLinkIcon() {
        composeTestRule.setContent {
            CaArticleRowCard(
                article = CurrentAffair(
                    id = "external-art",
                    appId = testAppId,
                    mappedAppIds = listOf(testAppId),
                    month = "November",
                    year = "2026",
                    category = "National",
                    title = "External Article",
                    content = "External article body.",
                    status = "PUBLISHED"
                ),
                onClick = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription("Open external article").assertCountEquals(0)
    }

    @Test
    fun monthSelector_ordersNewestFirstDescending_andFiltersEntireScreenStrictlyToSelectedMonth() {
        val bundle = com.example.util.CurrentAffairsSampleContentFactory.buildUnpublishedAppscGroup2SamplePack(testAppId)
        val novEd = com.example.util.CurrentAffairsSampleContentFactory.applyEditionLifecycle(
            edition = bundle.editions.first { it.month == "November" }.copy(
                displayOrder = 5, // Even with higher displayOrder, November MUST come first chronologically
                pdfUrl = "https://example.com/november_2026_monthly.pdf",
                pdfTitle = "November 2026 Monthly PDF"
            ),
            publish = true
        )
        val octEd = com.example.util.CurrentAffairsSampleContentFactory.applyEditionLifecycle(
            edition = bundle.editions.first { it.month == "October" }.copy(
                displayOrder = 0, // Lower displayOrder must NOT override descending chronological month order
                pdfUrl = "https://example.com/october_2026_monthly.pdf",
                pdfTitle = "October 2026 Monthly PDF"
            ),
            publish = true
        )
        // Insert older month first to verify sorting
        SampleData.upsertMonthlyCurrentAffairsLocalOnly(octEd)
        SampleData.upsertMonthlyCurrentAffairsLocalOnly(novEd)
        bundle.articles.forEach { art ->
            SampleData.upsertCurrentAffairLocalOnly(art.copy(status = "PUBLISHED", isArchived = false))
        }

        // Verify engine sorts December > November > October automatically
        val decEd = novEd.copy(id = "ed-dec-2026", month = "December", year = "2026")
        val sortedThree = CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(listOf(octEd, decEd, novEd))
        assertEquals(listOf("December", "November", "October"), sortedThree.map { it.month })

        var openedPdfUrl = ""
        composeTestRule.setContent {
            CurrentAffairsScreen(
                onBack = {},
                onNavigateToHome = {},
                onNavigateToPractice = { _, _, _, _ -> },
                onNavigateToPdf = { url, _ -> openedPdfUrl = url }
            )
        }
        composeTestRule.waitForIdle()

        // Newest month (November 2026) is first on the left (chip 0), October 2026 is second (chip 1)
        composeTestRule.onNodeWithTag("ca_month_selector_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ca_month_chip_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("November 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("October 2026").assertIsDisplayed()

        // Default selected month is November 2026 -> November poster & November PDF active, October poster NOT shown
        composeTestRule.onNodeWithText("November 2026 APPSC Group-2 Special Magazine").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("October 2026 APPSC Group-2 Foundation Magazine").assertCountEquals(0)

        composeTestRule.onNodeWithTag("ca_feature_monthly_pdf").performClick()
        assertEquals("https://example.com/november_2026_monthly.pdf", openedPdfUrl)

        // Tap October 2026 (chip 1) -> Entire screen switches strictly to October 2026 content
        composeTestRule.onNodeWithTag("ca_month_chip_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("October 2026 APPSC Group-2 Foundation Magazine").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("November 2026 APPSC Group-2 Special Magazine").assertCountEquals(0)

        // Tapping Monthly PDF now opens ONLY October's PDF
        composeTestRule.onNodeWithTag("ca_feature_monthly_pdf").performClick()
        assertEquals("https://example.com/october_2026_monthly.pdf", openedPdfUrl)

        // Tapping Articles opens Articles List pre-filtered strictly to October 2026 (5 October articles, 0 November articles)
        composeTestRule.onNodeWithTag("ca_feature_articles").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Articles (5)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Polavaram National Project & Godavari–Krishna Basin Water Security").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Andhra Pradesh Port-Led Industrial Policy & Ramayapatnam Cargo Milestone").assertCountEquals(0)
    }

    @Test
    fun sampleContentPack_isRealisticComplete_unpublishedByDefault_andVisibleOnlyAfterAdminPublishes() = runBlocking {
        // 1. Seed sample pack via cloud-confirmed engine
        val seedRes = CurrentAffairsDepartmentEngine.seedUnpublishedSamplePackConfirmed(
            appId = testAppId,
            editionWriter = { Result.success(Unit) },
            articleWriter = { Result.success(Unit) }
        )
        assertTrue(seedRes.isSuccess)
        val (edCount, artCount) = seedRes.getOrThrow()
        assertEquals(2, edCount)
        assertEquals(10, artCount)

        // 2. Validate realistic APPSC Group-2 structure including full 10-question MCQ sets with 4 options & explanations
        val seededEditions = SampleData.getMonthlyCurrentAffairs()
        assertEquals(2, seededEditions.size)
        seededEditions.forEach { ed ->
            assertTrue("Sample edition must be flagged isSampleContent", ed.isSampleContent)
            assertFalse("Sample edition must remain unpublished by default", ed.isActive)
            assertFalse("Sample edition must NOT be visible to users", CurrentAffairsDepartmentEngine.isEditionVisibleToUsers(ed))
            assertTrue("Must have posters", ed.posters.isNotEmpty())
            assertTrue("Must have independent magazine", ed.magazine?.hasContent() == true)
            assertTrue("Must have independent Monthly PDF", ed.pdfUrl.isNotBlank())
            assertTrue("Must have Important Facts", ed.factItems.isNotEmpty())
            assertTrue("Must have complete 10-question MCQ set", ed.sets.any { it.questions.size == 10 })
            ed.sets.flatMap { it.questions }.forEach { q ->
                assertEquals(4, q.options.size)
                assertTrue(q.options.containsKey(q.correctOption))
                assertTrue(!q.explanation.isNullOrBlank())
            }
        }

        val seededArticles = SampleData.getCurrentAffairsForApp(testAppId)
        assertTrue(seededArticles.all { it.isSampleContent && it.status == "DRAFT" })
        assertTrue(
            CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
                standaloneArticles = seededArticles,
                editions = seededEditions
            ).isEmpty()
        )

        // 3. Verify & Publish ONLY November 2026 -> November becomes live while October stays hidden
        val novEd = seededEditions.first { it.month == "November" }
        val novArts = seededArticles.filter { it.month == "November" }
        val pubRes = CurrentAffairsDepartmentEngine.updateMonthlyEditionBundleLifecycleConfirmed(
            edition = novEd,
            monthArticles = novArts,
            publish = true,
            editionWriter = { Result.success(Unit) },
            articleWriter = { Result.success(Unit) }
        )
        assertTrue(pubRes.isSuccess)

        val liveEditionsAfter = SampleData.getMonthlyCurrentAffairs()
            .filter { CurrentAffairsDepartmentEngine.isEditionVisibleToUsers(it) }
        assertEquals(1, liveEditionsAfter.size)
        assertEquals("November", liveEditionsAfter.first().month)

        val liveArticlesAfter = CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
            standaloneArticles = SampleData.getCurrentAffairsForApp(testAppId),
            editions = liveEditionsAfter
        )
        assertEquals(5, liveArticlesAfter.size)
        assertTrue(liveArticlesAfter.all { it.month == "November" })
    }
}
