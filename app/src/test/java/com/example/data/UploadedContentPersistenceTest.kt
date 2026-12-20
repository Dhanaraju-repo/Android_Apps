package com.example.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.db.AppDatabase
import com.example.db.toDomain
import com.example.db.toEntity
import com.example.repository.toDomainQuestion
import com.example.repository.toEntity
import com.example.util.TenantLocalDataIsolation
import com.example.model.PdfDocumentModel
import com.example.model.PromotionalPosterModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UploadedContentPersistenceTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
    }

    @Test
    fun `uploaded media PDFs posters and card images survive restart in CatalogPersistenceStore`() {
        val localUriStr = CatalogPersistenceStore.saveLocalMediaBytes(
            context = context,
            assetId = "test_banner_01",
            bytes = byteArrayOf(1, 2, 3, 4, 5),
            extension = "jpg"
        )
        assertNotNull(localUriStr)
        val localFile = File(Uri.parse(localUriStr).path!!)
        assertTrue(localFile.exists())
        assertEquals(5L, localFile.length())

        val pdf = PdfDocumentModel(
            id = "pdf_persist_1",
            appId = "andhra-pradesh-appsc-group-2-en",
            title = "Polity Revision Notes",
            subjectId = "subj_1",
            pdfUrl = "https://cdn.example.com/polity.pdf",
            isPublished = true
        )
        CatalogPersistenceStore.savePdfDocuments(context, listOf(pdf))
        val restoredPdfs = CatalogPersistenceStore.loadPdfDocuments(context)
        assertEquals(1, restoredPdfs.size)
        assertEquals("Polity Revision Notes", restoredPdfs.first().title)

        val poster = PromotionalPosterModel(
            id = "poster_persist_1",
            appId = "andhra-pradesh-appsc-group-2-en",
            title = "Group-2 Crash Batch",
            imageUrl = localUriStr!!,
            promotionalText = "Join now"
        )
        CatalogPersistenceStore.savePosters(context, listOf(poster))
        val restoredPosters = CatalogPersistenceStore.loadPosters(context)
        assertEquals(1, restoredPosters.size)
        assertEquals(localUriStr, restoredPosters.first().imageUrl)
    }

    @Test
    fun `subjects units topics MCQs persist across Room CRUD and are preserved during remote sync`() = runBlocking {
        val db = AppDatabase.getDatabase(context)
        val appId = "andhra-pradesh-appsc-group-2-en"
        val uploadedSubject = Subject(
            id = "persist_subj_1",
            appId = appId,
            name = "Economy Special",
            imageUrl = "file:///data/user/0/example/files/uploaded_media/econ.jpg",
            units = listOf(
                UnitModel(
                    id = "persist_unit_1",
                    unitNumber = 1,
                    name = "Fiscal Policy",
                    topics = listOf(
                        TopicModel(id = "persist_topic_1", name = "Union Budget")
                    )
                )
            )
        )
        val uploadedMcq = Question(
            id = "persist_q_1",
            appId = appId,
            subjectId = "persist_subj_1",
            unitId = "persist_unit_1",
            topicId = "persist_topic_1",
            questionText = "Which Article presents the Annual Financial Statement?",
            options = mapOf("A" to "Article 110", "B" to "Article 112", "C" to "Article 280", "D" to "Article 360"),
            correctOption = "B",
            isActive = true
        )

        // Upload & persist
        CatalogPersistenceStore.markSubjectModifiedLocally(context, uploadedSubject.id)
        db.subjectDao().insertSubject(uploadedSubject.toEntity())
        db.questionDao().insertQuestions(listOf(uploadedMcq.toEntity(appId)))
        SampleData.subjectsState.removeAll { it.id == uploadedSubject.id }
        SampleData.subjectsState.add(uploadedSubject)
        SampleData.questionsState.removeAll { it.id == uploadedMcq.id }
        SampleData.questionsState.add(uploadedMcq)

        // Simulate remote refresh returning stale snapshot without the newly uploaded local subject
        SampleData.mergeRemoteSubjectsForApp(
            appId = appId,
            remoteSubjects = emptyList(),
            preserveLocalDirty = true
        )
        assertTrue(
            "Locally uploaded subject must not disappear during remote sync refresh",
            SampleData.subjectsState.any { it.id == "persist_subj_1" }
        )

        // Simulate update
        val updatedMcq = uploadedMcq.copy(questionText = "Updated Fiscal MCQ")
        db.questionDao().insertQuestions(listOf(updatedMcq.toEntity(appId)))
        val retrievedSubjects = db.subjectDao().getAllSubjects().firstOrNull().orEmpty().map { it.toDomain() }
        val retrievedQuestions = db.questionDao().getAllQuestionsEveryAppDirect().map { it.toDomainQuestion() }
        assertTrue(retrievedSubjects.any { it.id == "persist_subj_1" && it.imageUrl == uploadedSubject.imageUrl })
        assertEquals("Updated Fiscal MCQ", retrievedQuestions.first { it.id == "persist_q_1" }.questionText)

        // Simulate user account deletion -> catalog MUST survive
        TenantLocalDataIsolation.clearUserScopedData(db)
        val afterUserClearSubjects = db.subjectDao().getAllSubjects().firstOrNull().orEmpty()
        val afterUserClearQuestions = db.questionDao().getAllQuestionsEveryAppDirect()
        assertTrue(afterUserClearSubjects.any { it.id == "persist_subj_1" })
        assertTrue(afterUserClearQuestions.any { it.id == "persist_q_1" })

        // Explicit delete
        CatalogPersistenceStore.markSubjectDeleted(context, "persist_subj_1")
        db.subjectDao().deleteSubjectById("persist_subj_1")
        db.questionDao().deleteQuestionById("persist_q_1")
        assertNull(db.subjectDao().getAllSubjects().firstOrNull()?.find { it.id == "persist_subj_1" })
        assertFalse(db.questionDao().getAllQuestionsEveryAppDirect().any { it.id == "persist_q_1" })
        Shadows.shadowOf(context.mainLooper).idle()
    }
}
