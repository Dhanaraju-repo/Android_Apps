package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.CdnStorageConfig
import com.example.model.Subject
import com.example.model.TenantAuthBinding
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.util.AdminFirebaseAuthManager
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.util.CdnConfigManager
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearningAcademyFixesVerificationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CdnConfigManager.resetForTesting()
        AdminSessionManager.setAdminLoggedIn(context, false)
        AdminFirebaseAuthManager.invalidateVerifiedSessionCache("test_setup")
    }

    @After
    fun tearDown() {
        CdnConfigManager.resetForTesting()
        AdminSessionManager.setAdminLoggedIn(context, false)
        AdminFirebaseAuthManager.invalidateVerifiedSessionCache("test_teardown")
        SampleData.questionsState.removeAll { it.id.startsWith("test_fix_") || it.subjectId.startsWith("subj_fix_") }
        SampleData.subjectsState.removeAll { it.id.startsWith("subj_fix_") }
    }

    // -------------------------------------------------------------------------
    // 1. IMAGE DISPLAY & CDN RESOLUTION TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `stale local r2 dev preference auto-migrates to active custom CDN and builds ordered fallback chain`() {
        val prefs = context.getSharedPreferences("central_cdn_storage_config_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("cdn_base_url", CdnStorageConfig.LEGACY_R2_DEV_BASE_URL)
            .putBoolean("enabled", true)
            .putBoolean("is_from_remote", false)
            .apply()

        CdnConfigManager.initialize(context)

        assertEquals(
            "https://app-cdn.learning-academy.in",
            CdnConfigManager.getActiveCdnBaseUrl()
        )

        val uploadedCardUrl =
            "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/andhra-pradesh-appsc-group-2/card_artwork/subject_polity.jpg"
        val resolved = CdnConfigManager.resolveImageUrl(uploadedCardUrl)
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/andhra-pradesh-appsc-group-2/card_artwork/subject_polity.jpg",
            resolved
        )

        val candidates = CdnConfigManager.buildFallbackCandidateUrls(uploadedCardUrl)
        assertEquals(2, candidates.size)
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/andhra-pradesh-appsc-group-2/card_artwork/subject_polity.jpg",
            candidates[0]
        )
        assertEquals(uploadedCardUrl, candidates[1])
    }

    @Test
    fun `firebase storage and external image URLs pass through unmodified in fallback candidates`() {
        val firebaseStorageUrl =
            "https://firebasestorage.googleapis.com/v0/b/android-apps-001.firebasestorage.app/o/card_artwork%2Fsubj.jpg?alt=media&token=abc"
        assertEquals(firebaseStorageUrl, CdnConfigManager.resolveImageUrl(firebaseStorageUrl))
        assertEquals(listOf(firebaseStorageUrl), CdnConfigManager.buildFallbackCandidateUrls(firebaseStorageUrl))
    }

    // -------------------------------------------------------------------------
    // 2. STRICT SUBJECT / UNIT / TOPIC MCQ MAPPING & STATISTICS TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `uploaded MCQs map strictly to Subject, Unit, or Topic level and update container counts accurately`() {
        val appId = TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID
        val legacyAliasAppId = TenantAuthBinding.LEGACY_DEFAULT_INTERNAL_TENANT_ID
        val otherAppId = TenantAuthBinding.AP_DSC_INTERNAL_TENANT_ID

        val subjId = "subj_fix_polity"
        val unitId = "unit_fix_constitution"
        val topicId = "topic_fix_fundamental_rights"

        val topic = TopicModel(id = topicId, name = "Fundamental Rights")
        val unit = UnitModel(id = unitId, name = "Indian Constitution", topics = listOf(topic))
        val subject = Subject(
            id = subjId,
            appId = appId,
            name = "Indian Polity",
            units = listOf(unit)
        )
        SampleData.subjectsState.removeAll { it.id == subjId }
        SampleData.subjectsState.add(subject)

        // A) Upload 2 MCQs explicitly at SUBJECT level (even if JSON has hierarchy metadata!)
        val subjectLevelHierarchyJson = """
            {
              "subject": "Indian Polity",
              "unit": "Should Not Auto Create Unit",
              "topic": "Should Not Attach Topic",
              "questions": [
                {
                  "question": "Subject-level question 1: Which article deals with Equality before Law?",
                  "options": ["Article 14", "Article 19", "Article 21", "Article 32"],
                  "correctAnswer": 0,
                  "explanation": "Article 14 guarantees equality before law."
                },
                {
                  "question": "Subject-level question 2: Who is the guardian of the Constitution?",
                  "options": ["Parliament", "Supreme Court", "President", "Cabinet"],
                  "correctAnswer": 1,
                  "explanation": "Supreme Court is the guardian."
                }
              ]
            }
        """.trimIndent()

        val subjectResult = SampleData.processUploadedMcqs(
            jsonString = subjectLevelHierarchyJson,
            subjectId = subjId,
            unitId = "",
            topicId = "",
            contentLevel = "SUBJECT",
            appId = legacyAliasAppId,
            allowDuplicates = true
        )
        assertTrue("Subject-level upload should succeed", subjectResult.isSuccess)
        assertEquals(2, subjectResult.getOrNull())

        // Verify subject-level MCQs stay strictly at Subject level and do NOT create extra units
        val refreshedSubjectAfterSubjectUpload = SampleData.subjectsState.first { it.id == subjId }
        assertEquals(1, refreshedSubjectAfterSubjectUpload.units.size)

        val directSubjectQs = SampleData.getDirectSubjectQuestions(subjId, appId)
        assertEquals(2, directSubjectQs.size)
        assertTrue(directSubjectQs.all { it.unitId.isBlank() && it.topicId.isBlank() && it.appId == appId })
        assertEquals(0, SampleData.getDirectUnitQuestions(subjId, unitId, appId).size)
        assertEquals(0, SampleData.getQuestionsForTopicFast(topicId, subjId, appId).size)

        // B) Upload 2 MCQs explicitly at UNIT level
        val unitLevelJson = """
            [
              {
                "question": "Unit-level question 1: When was the Constitution adopted?",
                "options": ["26 Nov 1949", "26 Jan 1950", "15 Aug 1947", "9 Dec 1946"],
                "correctAnswer": 0,
                "explanation": "Adopted on 26 November 1949."
              },
              {
                "question": "Unit-level question 2: Who chaired the Drafting Committee?",
                "options": ["Rajendra Prasad", "B. R. Ambedkar", "Nehru", "Patel"],
                "correctAnswer": 1,
                "explanation": "Dr. B. R. Ambedkar chaired the Drafting Committee."
              }
            ]
        """.trimIndent()

        val unitResult = SampleData.processUploadedMcqs(
            jsonString = unitLevelJson,
            subjectId = subjId,
            unitId = unitId,
            topicId = "",
            contentLevel = "UNIT",
            appId = appId,
            allowDuplicates = true
        )
        assertTrue("Unit-level upload should succeed", unitResult.isSuccess)
        assertEquals(2, unitResult.getOrNull())

        val directUnitQs = SampleData.getDirectUnitQuestions(subjId, unitId, appId)
        assertEquals(2, directUnitQs.size)
        assertTrue(directUnitQs.all { it.subjectId == subjId && it.unitId == unitId && it.topicId.isBlank() })
        // Direct Subject MCQs must remain exactly 2 (unit MCQs must NOT bleed into direct subject list)
        assertEquals(2, SampleData.getDirectSubjectQuestions(subjId, appId).size)
        assertEquals(0, SampleData.getQuestionsForTopicFast(topicId, subjId, appId).size)

        // C) Upload 1 MCQ explicitly at TOPIC level
        val topicLevelJson = """
            [
              {
                "question": "Topic-level question 1: Article 32 is called the heart and soul of the Constitution by whom?",
                "options": ["Gandhi", "B. R. Ambedkar", "Nehru", "Patel"],
                "correctAnswer": 1,
                "explanation": "Dr. B. R. Ambedkar called Article 32 the heart and soul."
              }
            ]
        """.trimIndent()

        val topicResult = SampleData.processUploadedMcqs(
            jsonString = topicLevelJson,
            subjectId = subjId,
            unitId = unitId,
            topicId = topicId,
            contentLevel = "TOPIC",
            appId = appId,
            allowDuplicates = true
        )
        assertTrue("Topic-level upload should succeed", topicResult.isSuccess)
        assertEquals(1, topicResult.getOrNull())

        // Verify strict level-exact queries
        assertEquals(2, SampleData.getDirectSubjectQuestions(subjId, appId).size)
        assertEquals(2, SampleData.getDirectUnitQuestions(subjId, unitId, appId).size)
        assertEquals(1, SampleData.getQuestionsForTopicFast(topicId, subjId, appId).size)

        // Verify container statistics counts (both canonical and legacy alias appId)
        assertEquals(5, SampleData.getQuestionsCountForSubject(subjId, appId))
        assertEquals(5, SampleData.getQuestionsCountForSubject(subjId, legacyAliasAppId))
        assertEquals(3, SampleData.getQuestionsCountForUnit(subjId, unitId, appId)) // 2 direct unit + 1 topic
        assertEquals(1, SampleData.getQuestionsCountForTopic(subjId, unitId, topicId, appId))

        // Verify multi-tenant isolation: another exam app sees ZERO of these questions
        assertEquals(0, SampleData.getQuestionsCountForSubject(subjId, otherAppId))
        assertEquals(0, SampleData.getDirectSubjectQuestions(subjId, otherAppId).size)
        assertEquals(0, SampleData.getDirectUnitQuestions(subjId, unitId, otherAppId).size)
    }

    // -------------------------------------------------------------------------
    // 3. ADMIN AUTHENTICATION, SESSION PERSISTENCE & LOGOUT SAFETY TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `admin session persists validly across navigation and clears only on explicit logout and expiry`() {
        val now = 1_800_000_000_000L
        val adminUid = "3XhAxWtS5tQcJsST6szBolzWNp42"
        val adminEmail = "sobhadhanaraju2@gmail.com"
        val adminTenant = TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID
        val adminAppId = TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID

        // Simulate verified Firebase Admin login
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = adminEmail,
            role = AdminRole.ADMIN,
            sessionAppId = adminAppId,
            nowMs = now
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = adminUid,
            tenantId = adminTenant,
            appId = adminAppId,
            tokenExpiryMillis = now + 3_600_000L
        )

        // Verified session must be active for the exact admin UID
        assertTrue(AdminSessionManager.hasActiveVerifiedAdminSession(context, adminUid, now + 60_000L))
        // Different UID must NEVER be treated as verified admin
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, "student_uid_999", now + 60_000L))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, null, now + 60_000L))

        // Explicit logout must clear all admin session state cleanly
        AdminSessionManager.setAdminLoggedIn(context, false)
        AdminFirebaseAuthManager.invalidateVerifiedSessionCache("explicit_logout_test")
        assertFalse(AdminSessionManager.isAdminLoggedIn(context, now + 60_000L))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, adminUid, now + 60_000L))

        // Re-login after logout restores verified session cleanly
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = adminEmail,
            role = AdminRole.ADMIN,
            sessionAppId = adminAppId,
            nowMs = now + 120_000L
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = adminUid,
            tenantId = adminTenant,
            appId = adminAppId,
            tokenExpiryMillis = now + 3_720_000L
        )
        assertTrue(AdminSessionManager.hasActiveVerifiedAdminSession(context, adminUid, now + 125_000L))

        // Expired session must fail closed
        assertFalse(
            AdminSessionManager.hasActiveVerifiedAdminSession(
                context,
                adminUid,
                now + AdminSessionManager.DEFAULT_SESSION_TTL_MS + 200_000L
            )
        )
    }

    @Test
    fun `transient connectivity failures are distinguished from authorization denials`() {
        assertTrue(AdminFirebaseAuthManager.isTransientConnectivityFailure(IOException("Network unreachable")))
        assertTrue(
            AdminFirebaseAuthManager.isTransientConnectivityFailure(
                FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)
            )
        )
        assertTrue(
            AdminFirebaseAuthManager.isTransientConnectivityFailure(
                FirebaseFirestoreException("Timeout", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
            )
        )

        // Authorization denials must NEVER be treated as transient connectivity failures
        assertFalse(
            AdminFirebaseAuthManager.isTransientConnectivityFailure(
                FirebaseFirestoreException("Permission denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            )
        )
        assertFalse(AdminFirebaseAuthManager.isTransientConnectivityFailure(SecurityException("Unauthorized")))
    }
}
