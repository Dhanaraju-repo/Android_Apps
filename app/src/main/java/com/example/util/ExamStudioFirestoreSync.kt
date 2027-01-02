package com.example.util

import android.content.Context
import android.util.Log
import com.example.model.ExamConfiguration
import com.example.model.ExamTemplate
import com.example.model.GeneratedMockTest
import com.example.model.MockTestAttemptRecord
import com.example.model.PdfExportRecord
import com.example.model.TenantAccountIdentity
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Strictly private, tenant- and UID-isolated Firestore persistence for Exam Paper Creation Studio.
 * Stores user blueprints, papers, templates, attempts, and PDF export logs exclusively under:
 *   /apps/{appId}/users/{uid}/exam_configurations/{configurationId}
 *   /apps/{appId}/users/{uid}/exam_papers/{paperId}
 *   /apps/{appId}/users/{uid}/exam_templates/{templateId}
 *   /apps/{appId}/users/{uid}/exam_attempts/{attemptId}
 *   /apps/{appId}/users/{uid}/pdf_exports/{exportId}
 *
 * Read-only Question Bank collections are never modified here.
 */
object ExamStudioFirestoreSync {
    private const val TAG = "ExamStudioFirestoreSync"
    private val gson = Gson()

    private fun userRoot(identity: TenantAccountIdentity) =
        FirebaseSyncManager.firestore
            .collection("apps")
            .document(identity.appId)
            .collection("users")
            .document(identity.uid)

    private fun scopeFields(identity: TenantAccountIdentity): Map<String, Any> = mapOf(
        "uid" to identity.uid,
        "firebaseUid" to identity.uid,
        "userId" to identity.uid,
        "appId" to identity.appId,
        "internalAppTenantId" to identity.appId,
        "firebaseAuthTenantId" to identity.firebaseAuthTenantId,
        "firebaseProjectId" to identity.firebaseProjectId
    )

    suspend fun syncPaperToPrivateCloud(context: Context, test: GeneratedMockTest) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(test.appId, context) ?: return@withContext
        try {
            val payload = HashMap<String, Any>(scopeFields(identity)).apply {
                put("id", test.id)
                put("title", test.title)
                put("examType", test.examType)
                put("testMode", test.testMode.name)
                put("examMode", test.examMode)
                put("totalQuestions", test.totalQuestions)
                put("durationMinutes", test.durationMinutes)
                put("totalMarks", test.totalMarks)
                put("positiveMarks", test.positiveMarks)
                put("negativeMarks", test.negativeMarks)
                put("paperVersion", test.paperVersion)
                put("configurationId", test.configurationId)
                put("isDraft", test.isDraft)
                put("isArchived", test.isArchived)
                put("status", test.status)
                put("createdAt", test.createdAt)
                put("updatedAt", System.currentTimeMillis())
                put("payloadJson", gson.toJson(test))
            }
            userRoot(identity)
                .collection("exam_papers")
                .document(test.id)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped private cloud sync for paper ${test.id}: ${e.message}")
        }
    }

    suspend fun deletePaperFromPrivateCloud(context: Context, appId: String, paperId: String) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext
        try {
            userRoot(identity)
                .collection("exam_papers")
                .document(paperId)
                .delete()
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped cloud delete for paper $paperId: ${e.message}")
        }
    }

    suspend fun syncConfigurationToPrivateCloud(context: Context, config: ExamConfiguration) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(config.appId, context) ?: return@withContext
        try {
            val payload = HashMap<String, Any>(scopeFields(identity)).apply {
                put("configurationId", config.configurationId)
                put("title", config.title)
                put("examCategory", config.examCategory)
                put("testMode", config.testMode.name)
                put("totalQuestions", config.totalQuestions)
                put("durationMinutes", config.durationMinutes)
                put("isDraft", config.isDraft)
                put("latestPaperVersion", config.latestPaperVersion)
                put("updatedAt", config.updatedAt)
                put("payloadJson", gson.toJson(config))
            }
            userRoot(identity)
                .collection("exam_configurations")
                .document(config.configurationId)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped private cloud sync for config ${config.configurationId}: ${e.message}")
        }
    }

    suspend fun syncTemplateToPrivateCloud(context: Context, template: ExamTemplate) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(template.appId, context) ?: return@withContext
        try {
            val payload = HashMap<String, Any>(scopeFields(identity)).apply {
                put("id", template.id)
                put("templateName", template.templateName)
                put("examCategory", template.examCategory)
                put("testMode", template.testMode.name)
                put("totalQuestions", template.totalQuestions)
                put("durationMinutes", template.durationMinutes)
                put("updatedAt", template.updatedAt)
                put("payloadJson", gson.toJson(template))
            }
            userRoot(identity)
                .collection("exam_templates")
                .document(template.id)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped private cloud sync for template ${template.id}: ${e.message}")
        }
    }

    suspend fun syncAttemptToPrivateCloud(
        context: Context,
        test: GeneratedMockTest,
        record: MockTestAttemptRecord
    ) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(test.appId, context) ?: return@withContext
        try {
            val payload = HashMap<String, Any>(scopeFields(identity)).apply {
                put("attemptId", record.attemptId)
                put("paperId", test.id)
                put("paperTitle", test.title)
                put("paperVersion", record.paperVersion)
                put("attemptNumber", record.attemptNumber)
                put("score", record.score)
                put("totalMarks", record.totalMarks)
                put("correctAnswers", record.correctAnswers)
                put("wrongAnswers", record.wrongAnswers)
                put("unanswered", record.unanswered)
                put("timeTakenSeconds", record.timeTakenSeconds)
                put("percentage", record.percentage)
                put("completedAt", record.completedAt)
                put("payloadJson", gson.toJson(record))
            }
            userRoot(identity)
                .collection("exam_attempts")
                .document(record.attemptId)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped private cloud sync for attempt ${record.attemptId}: ${e.message}")
        }
    }

    suspend fun syncPdfExportToPrivateCloud(context: Context, record: PdfExportRecord) = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(record.appId, context) ?: return@withContext
        try {
            val payload = HashMap<String, Any>(scopeFields(identity)).apply {
                put("exportId", record.exportId)
                put("paperId", record.paperId)
                put("paperTitle", record.paperTitle)
                put("paperVersion", record.paperVersion)
                put("documentType", record.documentType)
                put("title", record.title)
                put("fileName", record.fileName)
                put("fileSizeBytes", record.fileSizeBytes)
                put("createdAt", record.createdAt)
            }
            userRoot(identity)
                .collection("pdf_exports")
                .document(record.exportId)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Skipped private cloud sync for PDF export ${record.exportId}: ${e.message}")
        }
    }

    suspend fun fetchPrivatePapers(context: Context, appId: String): List<GeneratedMockTest> = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext emptyList()
        return@withContext try {
            val snap = userRoot(identity).collection("exam_papers").get().await()
            snap.documents.mapNotNull { doc ->
                val json = doc.getString("payloadJson") ?: return@mapNotNull null
                runCatching { gson.fromJson(json, GeneratedMockTest::class.java) }.getOrNull()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch private exam papers: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchPrivateTemplates(context: Context, appId: String): List<ExamTemplate> = withContext(Dispatchers.IO) {
        val identity = TenantAuthManager.currentAccountIdentity(appId, context) ?: return@withContext emptyList()
        return@withContext try {
            val snap = userRoot(identity).collection("exam_templates").get().await()
            snap.documents.mapNotNull { doc ->
                val json = doc.getString("payloadJson") ?: return@mapNotNull null
                runCatching { gson.fromJson(json, ExamTemplate::class.java) }.getOrNull()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch private exam templates: ${e.message}")
            emptyList()
        }
    }
}
