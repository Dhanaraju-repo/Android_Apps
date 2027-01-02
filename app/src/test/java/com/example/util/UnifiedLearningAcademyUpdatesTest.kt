package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil.request.Options
import coil.request.Parameters
import com.example.model.CdnStorageConfig
import com.example.model.CurrentAffair
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.isRtlLanguage
import com.example.ui.components.optimizeImageUrlForFhd
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnifiedLearningAcademyUpdatesTest {

    @Before
    fun setUp() {
        CdnConfigManager.resetForTesting()
        MultilingualExamManager.replaceUnifiedExams(null, MultilingualExamManager.defaultUnifiedExams())
        MultilingualExamManager.setActiveExam(null, "APPSC_GROUP_2")
    }

    @After
    fun tearDown() {
        CdnConfigManager.resetForTesting()
    }

    @Test
    fun readerLanguagesFollowStrictTwoLanguagePolicyAndExcludeUrdu() {
        val stateLangs = MultilingualExamManager.getReaderLanguagesForExam("APPSC_GROUP_2")
        assertEquals(listOf("en", "te"), stateLangs.map { it.code })
        assertFalse(stateLangs[0].isRtl)
        assertFalse(stateLangs[1].isRtl)

        val centralLangs = MultilingualExamManager.getReaderLanguagesForExam("SSC_MTS")
        assertEquals(listOf("en", "hi"), centralLangs.map { it.code })
        assertFalse(isRtlLanguage("te"))
        assertFalse(isRtlLanguage("hi"))
        assertFalse(isRtlLanguage("ur"))
    }

    @Test
    fun regionalTranslationsRequireAdminApprovalAndUrduAlwaysFallsBackToEnglish() {
        val draftQ = Question(
            id = "Q_POLICY_GATE",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            questionText = "Who is the constitutional head of India?",
            options = mapOf("A" to "Prime Minister", "B" to "President", "C" to "Chief Justice", "D" to "Speaker"),
            correctOption = "B",
            explanation = "The President is the constitutional head of state.",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Who is the constitutional head of India?",
                    options = mapOf("A" to "Prime Minister", "B" to "President", "C" to "Chief Justice", "D" to "Speaker"),
                    explanation = "The President is the constitutional head of state.",
                    isVerified = true
                ),
                "te" to LocalizedQuestionContent(
                    question = "భారతదేశ రాజ్యాంగ అధిపతి ఎవరు?",
                    options = mapOf("A" to "ప్రధాన మంత్రి", "B" to "రాష్ట్రపతి", "C" to "ప్రధాన న్యాయమూర్తి", "D" to "స్పీకర్"),
                    explanation = "రాష్ట్రపతి రాజ్యాంగ అధిపతి.",
                    isVerified = false
                ),
                "ur" to LocalizedQuestionContent(
                    question = "بھارت کا آئینی سربراہ کون ہے؟",
                    options = mapOf("A" to "وزیراعظم", "B" to "صدر"),
                    isVerified = true
                )
            )
        )

        // Legacy Urdu is always blocked and falls back to English
        val legacyUrduView = MultilingualExamManager.resolveLocalizedMcq(draftQ, "ur", requireVerified = true)
        assertFalse(legacyUrduView.isExactLanguageMatch)
        assertEquals("en", legacyUrduView.resolvedLanguageCode)

        // Unapproved Telugu also falls back to English
        val unapprovedView = MultilingualExamManager.resolveLocalizedMcq(draftQ, "te", requireVerified = true)
        assertFalse(unapprovedView.isExactLanguageMatch)
        assertEquals("en", unapprovedView.resolvedLanguageCode)
        assertEquals("Who is the constitutional head of India?", unapprovedView.questionText)

        // Approved Telugu displays immediately
        val approvedTeQ = draftQ.copy(
            languages = draftQ.languages + ("te" to draftQ.languages["te"]!!.copy(isVerified = true))
        )
        val approvedView = MultilingualExamManager.resolveLocalizedMcq(approvedTeQ, "te", requireVerified = true)
        assertTrue(approvedView.isExactLanguageMatch)
        assertEquals("te", approvedView.resolvedLanguageCode)
        assertEquals("భారతదేశ రాజ్యాంగ అధిపతి ఎవరు?", approvedView.questionText)
    }

    @Test
    fun externalArticleApprovalGatePublishesEnglishByDefaultAndGatesMotherTongueAndHindi() {
        val article = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-approval-1",
            appId = "andhra-pradesh-appsc-group-2-en",
            title = "Union Budget Highlights",
            externalUrl = "https://www.clearias.com/union-budget/",
            sourceWebsiteName = "ClearIAS",
            category = "Economy",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-20",
            status = "PUBLISHED",
            summary = "Key fiscal policy proposals.",
            localizedTitles = mapOf(
                "en" to "Union Budget Highlights",
                "te" to "కేంద్ర బడ్జెట్ ముఖ్యాంశాలు",
                "hi" to "केंद्रीय बजट की मुख्य बातें",
                "ur" to "مرکزی بجٹ کی جھلکیاں"
            ),
            localizedSummaries = mapOf(
                "en" to "Key fiscal policy proposals.",
                "te" to "ముఖ్యమైన ఆర్థిక విధాన ప్రతిపాదనలు.",
                "hi" to "प्रमुख राजकोषीय नीति प्रस्ताव।",
                "ur" to "اہم مالیاتی پالیسی تجاویز۔"
            ),
            approvedLanguages = mapOf(
                "en" to true,
                "te" to false,
                "hi" to true,
                "ur" to true
            )
        )

        // External articles always remain metadata-only (content == "")
        assertEquals("", article.content)
        assertTrue(article.isTranslationApproved("en"))
        assertEquals("en", article.resolveStudentLanguageCode("en"))

        // Retired Urdu is stripped/blocked even if passed in legacy payloads
        assertEquals("en", article.resolveStudentLanguageCode("ur"))

        // Telugu draft exists, but approved == false -> students fall back to English
        assertFalse(article.isTranslationApproved("te"))
        assertEquals("en", article.resolveStudentLanguageCode("te"))
        assertEquals("Union Budget Highlights", article.resolveLocalizedTitle("te"))

        // Hindi has approved == true -> students see Hindi title & summary
        assertTrue(article.isTranslationApproved("hi"))
        assertEquals("hi", article.resolveStudentLanguageCode("hi"))
        assertEquals("केंद्रीय बजट की मुख्य बातें", article.resolveLocalizedTitle("hi"))
        assertEquals("प्रमुख राजकोषीय नीति प्रस्ताव।", article.resolveLocalizedSummary("hi"))
    }

    @Test
    fun offlineDraftEngineRejectsRetiredUrduAndProducesValidDraftsForActiveLanguages() {
        val blockedUrdu = EducationalTranslationEngine.translateQuestion("What is the capital of India?", "ur")
        assertTrue(blockedUrdu.isBlank())

        val hindiDraft = EducationalTranslationEngine.translateQuestion("What is the capital of India?", "hi")
        assertTrue(hindiDraft.isNotBlank())
        assertFalse(hindiDraft.equals("What is the capital of India?", ignoreCase = true))
    }

    @Test
    fun fallbackCandidateUrlsPreserveDirectR2HostWhenBypassCdnRewriteIsSet() {
        CdnConfigManager.resetForTesting(
            CdnStorageConfig(
                cdnBaseUrl = "https://cdn.myexamapp.in",
                configVersion = 2L,
                enabled = true,
                isFromRemote = true
            )
        )
        val r2Url = "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/app-id/card_artwork/subject.jpg"
        assertEquals(
            "https://cdn.myexamapp.in/apps/app-id/card_artwork/subject.jpg",
            optimizeImageUrlForFhd(r2Url, rewriteCdn = true)
        )
        // When preparing fallback URLs, rewriteCdn = false must keep pub-*.r2.dev untouched
        assertEquals(r2Url, optimizeImageUrlForFhd(r2Url, rewriteCdn = false))

        // Coil mapper respects bypass_cdn_rewrite parameter on fallback retries
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mapper = CdnUrlCoilMapper()
        val bypassOptions = Options(
            context = context,
            parameters = Parameters.Builder().set("bypass_cdn_rewrite", true).build()
        )
        assertNull(mapper.map(r2Url, bypassOptions))

        val normalOptions = Options(context = context)
        assertNotNull(mapper.map(r2Url, normalOptions))
    }
}
