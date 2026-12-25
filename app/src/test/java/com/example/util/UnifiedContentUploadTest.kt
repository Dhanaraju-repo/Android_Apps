package com.example.util

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.ContentLevel
import com.example.model.ExamContentSourceModel
import com.example.model.PdfDocumentModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UnifiedContentUploadTest {

    private lateinit var context: Context

    private val testAppId = "app_unified_test_01"
    private val otherAppId = "app_unified_other_02"
    private val testSubjectId = "subj_unified_history"
    private val testUnitId = "unit_unified_ancient"
    private val testTopicId = "topic_unified_maurya"
    private val siblingTopicId = "topic_unified_gupta"

    private val tempFiles = mutableListOf<File>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PdfUploadSessionStore(context).clearSession()
        PdfUploadSessionStore(context).saveQueue(emptyList())
        UploadHistoryStore.clear(context)
        AdminSessionManager.setAdminLoggedIn(context, false)

        cleanupTestData()

        val topicA = TopicModel(
            id = testTopicId,
            appId = testAppId,
            name = "Mauryan Empire",
            subtopics = listOf("Ashoka Edicts"),
            displayOrder = 1
        )
        val topicB = TopicModel(
            id = siblingTopicId,
            appId = testAppId,
            name = "Gupta Empire",
            subtopics = listOf("Samudragupta"),
            displayOrder = 2
        )
        val unit = UnitModel(
            id = testUnitId,
            appId = testAppId,
            name = "Ancient India",
            unitNumber = 1,
            topics = listOf(topicA, topicB),
            displayOrder = 1
        )
        val subject = Subject(
            id = testSubjectId,
            appId = testAppId,
            name = "Unified Test History",
            category = "prelims",
            categories = listOf("prelims"),
            units = listOf(unit),
            displayOrder = 1
        )
        SampleData.subjectsState.add(subject)
    }

    @After
    fun tearDown() {
        cleanupTestData()
        tempFiles.forEach { runCatching { it.delete() } }
        tempFiles.clear()
        PdfUploadSessionStore(context).clearSession()
        PdfUploadSessionStore(context).saveQueue(emptyList())
        UploadHistoryStore.clear(context)
        AdminSessionManager.setAdminLoggedIn(context, false)
    }

    private fun cleanupTestData() {
        SampleData.subjectsState.removeAll { it.id == testSubjectId || it.appId == testAppId || it.appId == otherAppId }
        SampleData.questionsState.removeAll {
            it.appId == testAppId ||
                it.appId == otherAppId ||
                it.subjectId == testSubjectId ||
                it.id.startsWith("uni_q_")
        }
        SampleData.pdfDocumentsState.removeAll {
            it.appId == testAppId ||
                it.appId == otherAppId ||
                it.subjectId == testSubjectId ||
                it.id.startsWith("uni_pdf_")
        }
        SampleData.webUrlContentsState.removeAll {
            it.appId == testAppId ||
                it.appId == otherAppId ||
                it.subjectId == testSubjectId
        }
        SampleData.clearExamContentSourceModel(testAppId)
        SampleData.clearExamContentSourceModel(otherAppId)
        SampleData.invalidateQuestionIndex()
    }

    private fun createTempFile(prefix: String, suffix: String, bytes: ByteArray): File {
        val f = File.createTempFile(prefix, suffix, context.cacheDir)
        f.writeBytes(bytes)
        tempFiles.add(f)
        return f
    }

    private fun targetFor(level: ContentLevel): UploadDestinationTarget = UploadDestinationTarget(
        appId = testAppId,
        appName = "APPSC Test App",
        subjectId = testSubjectId,
        subjectName = "Unified Test History",
        unitId = if (level == ContentLevel.SUBJECT) "" else testUnitId,
        unitName = if (level == ContentLevel.SUBJECT) "" else "Ancient India",
        topicId = if (level == ContentLevel.TOPIC) testTopicId else "",
        topicName = if (level == ContentLevel.TOPIC) "Mauryan Empire" else "",
        level = level
    )

    // 1. JSON upload at Subject level
    @Test
    fun `01 JSON upload at Subject level validates detects JSON preserves metadata and scopes strictly to subject`() = runBlocking {
        val subjectJson = """
            {
              "mcqs": [
                {
                  "id": "uni_q_subj_1",
                  "question": "Who authored Arthashastra?",
                  "options": {"A": "Kautilya", "B": "Megasthenes", "C": "Panini", "D": "Kalidasa"},
                  "correctAnswer": "A",
                  "explanation": "Kautilya (Chanakya) authored the Arthashastra treatise.",
                  "category": "Prelims",
                  "tags": ["maurya", "polity"],
                  "difficulty": "Easy",
                  "source": "APPSC 2022",
                  "year": "2022"
                }
              ]
            }
        """.trimIndent()

        val jsonFile = createTempFile("subject_bank_", ".json", subjectJson.toByteArray(Charsets.UTF_8))
        val target = targetFor(ContentLevel.SUBJECT)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(jsonFile), target)

        assertEquals(DetectedFileType.JSON, inspection.detectedType)
        assertTrue("Subject JSON should be valid: ${inspection.validationError}", inspection.isValid)
        assertEquals(1, inspection.previewQuestions.size)

        val preview = inspection.previewQuestions.first()
        assertEquals("Kautilya (Chanakya) authored the Arthashastra treatise.", preview.explanation)
        assertEquals("Prelims", preview.customFields["category"])
        assertTrue(preview.tags.contains("maurya"))
        assertEquals("APPSC 2022", preview.source)
        assertEquals("2022", preview.year)

        val importResult = UnifiedUploadCoordinator.importValidatedJson(
            context = context,
            inspection = inspection,
            target = target
        )
        assertTrue("Subject import must succeed: ${importResult.exceptionOrNull()?.message}", importResult.isSuccess)
        assertEquals(1, importResult.getOrNull()?.importedCount)

        val stored = SampleData.questionsState.find {
            it.appId == testAppId && it.subjectId == testSubjectId && it.questionText.contains("Arthashastra")
        }
        assertNotNull("Imported Subject MCQ must be stored in SampleData", stored)
        assertEquals("", stored!!.unitId)
        assertEquals("", stored.topicId)
        assertEquals("SUBJECT", stored.contentLevel)
        assertEquals("Kautilya (Chanakya) authored the Arthashastra treatise.", stored.explanation)

        val history = UploadHistoryStore.getHistory(context)
        assertEquals(1, history.size)
        assertEquals("JSON", history.first().contentType)
        assertEquals("SUBJECT", history.first().level)
        assertEquals("COMPLETED", history.first().status)
    }

    // 2. JSON upload at Unit level
    @Test
    fun `02 JSON upload at Unit level preserves unitId and keeps topicId blank`() = runBlocking {
        val unitJson = """
            [
              {
                "id": "uni_q_unit_1",
                "questionText": "Which river Valley hosted Harappa?",
                "options": ["Ravi", "Godavari", "Krishna", "Cauvery"],
                "correctOption": "A",
                "explanation": "Harappa is located on the banks of the Ravi river.",
                "category": "Ancient History",
                "difficulty": "Medium"
              }
            ]
        """.trimIndent()

        val jsonFile = createTempFile("unit_bank_", ".json", unitJson.toByteArray(Charsets.UTF_8))
        val target = targetFor(ContentLevel.UNIT)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(jsonFile), target)

        assertEquals(DetectedFileType.JSON, inspection.detectedType)
        assertTrue("Unit JSON should pass: ${inspection.validationError}", inspection.isValid)

        val result = UnifiedUploadCoordinator.importValidatedJson(context, inspection, target)
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.importedCount)

        val stored = SampleData.questionsState.find {
            it.appId == testAppId && it.subjectId == testSubjectId && it.questionText.contains("Harappa")
        }
        assertNotNull(stored)
        assertEquals(testUnitId, stored!!.unitId)
        assertEquals("", stored.topicId)
        assertEquals("UNIT", stored.contentLevel)
    }

    // 3. JSON upload at Topic level
    @Test
    fun `03 JSON upload at Topic level imports MCQs cleanly without leaking into sibling topics`() = runBlocking {
        val topicJson = """
            {
              "subtopics": [
                {
                  "name": "Ashoka Inscriptions",
                  "mcqs": [
                    {
                      "id": "uni_q_topic_1",
                      "question": "Which script is used in most Ashokan edicts across India?",
                      "options": {"A": "Brahmi", "B": "Gupta", "C": "Vatteluttu", "D": "Modi"},
                      "correctAnswer": "A",
                      "explanation": "Brahmi script was used across the Indian subcontinent.",
                      "category": "Inscriptions"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val jsonFile = createTempFile("topic_bank_", ".json", topicJson.toByteArray(Charsets.UTF_8))
        val target = targetFor(ContentLevel.TOPIC)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(jsonFile), target)

        assertEquals(DetectedFileType.JSON, inspection.detectedType)
        assertTrue(inspection.isValid)

        val result = UnifiedUploadCoordinator.importValidatedJson(context, inspection, target)
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.importedCount)

        val topicQs = SampleData.getQuestionsForPractice(testSubjectId, testUnitId, testTopicId, "", testAppId)
        val siblingQs = SampleData.getQuestionsForPractice(testSubjectId, testUnitId, siblingTopicId, "", testAppId)

        assertTrue(topicQs.any { it.questionText.contains("Ashokan edicts") })
        assertTrue(siblingQs.none { it.questionText.contains("Ashokan edicts") })
    }

    // 4. PDF upload at Subject level
    @Test
    fun `04 PDF upload at Subject level detects PDF sets normalized path and resolves Subject PDFs only`() = runBlocking {
        val pdfFile = createTempFile("subject_notes_", ".pdf", "%PDF-1.7\n%Subject PDF content".toByteArray())
        val target = targetFor(ContentLevel.SUBJECT)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(pdfFile), target)

        assertEquals(DetectedFileType.PDF, inspection.detectedType)
        assertTrue("Valid Subject PDF must pass: ${inspection.validationError}", inspection.isValid)
        assertEquals("1.7", inspection.detectedPdfVersion)

        val subjectDoc = PdfDocumentModel(
            id = "uni_pdf_subj_1",
            appId = target.appId,
            subjectId = target.subjectId,
            unitId = target.effectiveUnitId,
            topicId = target.effectiveTopicId,
            title = "Complete History Syllabus Compendium",
            fileName = inspection.fileName,
            pdfUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/subject.pdf",
            fileSizeBytes = inspection.sizeBytes,
            isPublished = true,
            storagePath = "pdf_documents/${target.appId}/${target.subjectId}/subject/subject_1_${inspection.fileName}"
        )
        assertTrue(subjectDoc.isSubjectLevel)
        assertFalse(subjectDoc.isUnitLevel)
        assertFalse(subjectDoc.isTopicLevel)

        SampleData.savePdfDocument(subjectDoc)

        val subjectPdfs = SampleData.getPdfsForSubject(testAppId, testSubjectId)
        val unitPdfs = SampleData.getPdfsForUnit(testAppId, testSubjectId, testUnitId)
        val topicPdfs = SampleData.getPdfsForTopic(testAppId, testSubjectId, testUnitId, testTopicId)

        assertTrue(subjectPdfs.any { it.id == "uni_pdf_subj_1" })
        assertFalse("Subject PDF must not bleed into Unit query", unitPdfs.any { it.id == "uni_pdf_subj_1" })
        assertFalse("Subject PDF must not bleed into Topic query", topicPdfs.any { it.id == "uni_pdf_subj_1" })
    }

    // 5. PDF upload at Unit level
    @Test
    fun `05 PDF upload at Unit level resolves exclusively for target unit`() = runBlocking {
        val pdfFile = createTempFile("unit_notes_", ".pdf", "%PDF-1.5\n%Unit PDF".toByteArray())
        val target = targetFor(ContentLevel.UNIT)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(pdfFile), target)

        assertEquals(DetectedFileType.PDF, inspection.detectedType)
        assertTrue(inspection.isValid)

        val unitDoc = PdfDocumentModel(
            id = "uni_pdf_unit_1",
            appId = target.appId,
            subjectId = target.subjectId,
            unitId = target.effectiveUnitId,
            topicId = target.effectiveTopicId,
            title = "Ancient India Revision Notes",
            fileName = inspection.fileName,
            pdfUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/unit.pdf",
            fileSizeBytes = inspection.sizeBytes,
            isPublished = true,
            storagePath = "pdf_documents/${target.appId}/${target.subjectId}/${target.effectiveUnitId}/unit_1_${inspection.fileName}"
        )
        assertFalse(unitDoc.isSubjectLevel)
        assertTrue(unitDoc.isUnitLevel)
        assertFalse(unitDoc.isTopicLevel)

        SampleData.savePdfDocument(unitDoc)

        val subjectPdfs = SampleData.getPdfsForSubject(testAppId, testSubjectId)
        val unitPdfs = SampleData.getPdfsForUnit(testAppId, testSubjectId, testUnitId)
        val topicPdfs = SampleData.getPdfsForTopic(testAppId, testSubjectId, testUnitId, testTopicId)

        assertFalse("Unit PDF must not appear in Subject PDFs", subjectPdfs.any { it.id == "uni_pdf_unit_1" })
        assertTrue(unitPdfs.any { it.id == "uni_pdf_unit_1" })
        assertFalse("Unit PDF must not appear in Topic PDFs", topicPdfs.any { it.id == "uni_pdf_unit_1" })
    }

    // 6. PDF upload at Topic level
    @Test
    fun `06 PDF upload at Topic level resolves exclusively for target topic`() = runBlocking {
        val pdfFile = createTempFile("topic_notes_", ".pdf", "%PDF-1.6\n%Topic PDF".toByteArray())
        val target = targetFor(ContentLevel.TOPIC)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(pdfFile), target)

        assertEquals(DetectedFileType.PDF, inspection.detectedType)
        assertTrue(inspection.isValid)

        val topicDoc = PdfDocumentModel(
            id = "uni_pdf_topic_1",
            appId = target.appId,
            subjectId = target.subjectId,
            unitId = target.effectiveUnitId,
            topicId = target.effectiveTopicId,
            title = "Mauryan Empire Edicts PDF",
            fileName = inspection.fileName,
            pdfUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/topic.pdf",
            fileSizeBytes = inspection.sizeBytes,
            isPublished = true,
            storagePath = "pdf_documents/${target.appId}/${target.subjectId}/${target.effectiveUnitId}/${target.effectiveTopicId}_1_${inspection.fileName}"
        )
        assertFalse(topicDoc.isSubjectLevel)
        assertFalse(topicDoc.isUnitLevel)
        assertTrue(topicDoc.isTopicLevel)

        SampleData.savePdfDocument(topicDoc)

        assertTrue(SampleData.getPdfsForTopic(testAppId, testSubjectId, testUnitId, testTopicId).any { it.id == "uni_pdf_topic_1" })
        assertFalse(SampleData.getPdfsForTopic(testAppId, testSubjectId, testUnitId, siblingTopicId).any { it.id == "uni_pdf_topic_1" })
        assertFalse(SampleData.getPdfsForUnit(testAppId, testSubjectId, testUnitId).any { it.id == "uni_pdf_topic_1" })
        assertFalse(SampleData.getPdfsForSubject(testAppId, testSubjectId).any { it.id == "uni_pdf_topic_1" })
    }

    // 7. Invalid JSON rejection (syntax, schema, duplicates, and disguised PDF)
    @Test
    fun `07 Invalid JSON syntax schema missing fields duplicates and disguised PDF are strictly rejected`() {
        val target = targetFor(ContentLevel.TOPIC)

        // 7a: Broken JSON syntax
        val brokenSyntax = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/broken.json",
            fileName = "broken.json",
            mimeType = "application/json",
            sizeBytes = 32L,
            headerBytes = "{ \"mcqs\": [ { broken ".toByteArray(),
            textPayload = "{ \"mcqs\": [ { broken ",
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertEquals(DetectedFileType.JSON, brokenSyntax.detectedType)
        assertFalse("Malformed JSON must be rejected", brokenSyntax.isValid)

        // 7b: Valid JSON syntax but missing MCQ options / question text
        val invalidSchemaPayload = """{"mcqs": [{"id": "q1", "question": "No options here"}]}"""
        val invalidSchema = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/bad_schema.json",
            fileName = "bad_schema.json",
            mimeType = "application/json",
            sizeBytes = invalidSchemaPayload.length.toLong(),
            headerBytes = invalidSchemaPayload.toByteArray(),
            textPayload = invalidSchemaPayload,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertFalse("JSON missing options schema must be rejected", invalidSchema.isValid)

        // 7c: Duplicate question IDs detected inside file + DB & blocked when strict
        val existing = listOf(
            Question(
                id = "${testTopicId}_dup_id_1",
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = testUnitId,
                topicId = testTopicId,
                questionText = "Existing Question?",
                options = mapOf("A" to "1", "B" to "2", "C" to "3", "D" to "4"),
                correctOption = "A"
            )
        )
        val dupJson = """
            {
              "mcqs": [
                {"id": "dup_id_1", "question": "Q1?", "options": {"A": "1", "B": "2"}, "correctAnswer": "A"},
                {"id": "dup_id_1", "question": "Q2?", "options": {"A": "3", "B": "4"}, "correctAnswer": "B"}
              ]
            }
        """.trimIndent()
        val dupInspection = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/dups.json",
            fileName = "dups.json",
            mimeType = "application/json",
            sizeBytes = dupJson.length.toLong(),
            headerBytes = dupJson.toByteArray(),
            textPayload = dupJson,
            target = target,
            existingQuestions = existing,
            subjects = SampleData.subjectsState
        )
        assertTrue(dupInspection.hasDuplicateIds)
        assertTrue(dupInspection.duplicateQuestionIdsInFile.contains("dup_id_1"))
        assertTrue(dupInspection.duplicateQuestionIdsInDb.any { it.contains("dup_id_1") })

        val blockedDupResult = runBlocking {
            UnifiedUploadCoordinator.importValidatedJson(
                context = context,
                inspection = dupInspection,
                target = target,
                allowDuplicates = false,
                blockOnDuplicateIds = true
            )
        }
        assertTrue("Duplicate ID import must fail when blockOnDuplicateIds=true", blockedDupResult.isFailure)

        // 7d: Mutual exclusion - PDF bytes disguised with .json filename/MIME
        val disguisedPdf = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/sneaky.json",
            fileName = "sneaky.json",
            mimeType = "application/json",
            sizeBytes = 256L,
            headerBytes = "%PDF-1.7\n1 0 obj".toByteArray(),
            textPayload = null,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertFalse("PDF bytes disguised as .json must be rejected", disguisedPdf.isValid)
        assertTrue(disguisedPdf.validationError.orEmpty().contains("PDF", ignoreCase = true))
    }

    // 8. Invalid PDF rejection (disguised JSON, corrupt header, 0-byte, and >3GB)
    @Test
    fun `08 Invalid PDFs including JSON disguised as pdf corrupted header zero bytes and over 3GB are rejected`() {
        val target = targetFor(ContentLevel.UNIT)

        // 8a: Mutual exclusion - JSON content disguised as .pdf
        val jsonBytes = """{"mcqs": [{"question": "Sneaky"}]}""".toByteArray()
        val jsonAsPdf = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/sneaky.pdf",
            fileName = "sneaky.pdf",
            mimeType = "application/pdf",
            sizeBytes = jsonBytes.size.toLong(),
            headerBytes = jsonBytes,
            textPayload = null,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertEquals(DetectedFileType.PDF, jsonAsPdf.detectedType)
        assertFalse("JSON inside a .pdf must be rejected", jsonAsPdf.isValid)
        assertTrue(jsonAsPdf.validationError.orEmpty().contains("JSON", ignoreCase = true))

        // Ensuring coordinator refuses to pass it to JSON pipeline or PDF pipeline
        val blockAsJson = runBlocking {
            UnifiedUploadCoordinator.importValidatedJson(context, jsonAsPdf, target)
        }

        assertTrue(blockAsJson.isFailure)
        val blockAsPdf = UnifiedUploadCoordinator.startPdfUpload(context, jsonAsPdf, target, "Disguised")
        assertTrue(blockAsPdf.isFailure)

        // 8b: Corrupt header (HTML)
        val htmlAsPdf = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/corrupt.pdf",
            fileName = "corrupt.pdf",
            mimeType = "application/pdf",
            sizeBytes = 2048L,
            headerBytes = "<html><body>404 Not Found</body></html>".toByteArray(),
            textPayload = null,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertFalse(htmlAsPdf.isValid)

        // 8c: 0-byte PDF
        val zeroBytePdf = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/empty.pdf",
            fileName = "empty.pdf",
            mimeType = "application/pdf",
            sizeBytes = 0L,
            headerBytes = ByteArray(0),
            textPayload = null,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertFalse(zeroBytePdf.isValid)

        // 8d: Over 3 GB PDF
        val overLimitPdf = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/over3gb.pdf",
            fileName = "over3gb.pdf",
            mimeType = "application/pdf",
            sizeBytes = PdfUploadMetricsCalculator.MAX_PDF_UPLOAD_BYTES + 1L,
            headerBytes = "%PDF-1.7\n".toByteArray(),
            textPayload = null,
            target = target,
            existingQuestions = emptyList(),
            subjects = SampleData.subjectsState
        )
        assertFalse("Files > 3 GiB must be rejected", overLimitPdf.isValid)
        assertTrue(overLimitPdf.validationError.orEmpty().contains("3.00 GB"))
    }

    // 9. Large PDF upload & recovery (3 GB O(1) RAM inspection + resumable session restore + history persistence)
    @Test
    fun `URL save rejects the same normalized URL across destinations`() = runBlocking {
        SampleData.setExamContentSourceModel(testAppId, ExamContentSourceModel.URL)
        val firstTarget = targetFor(ContentLevel.TOPIC)
        val first = UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
            context = context,
            target = firstTarget,
            rawUrl = "https://example.gov.in/resource",
            title = "First destination"
        )
        assertTrue(first.isSuccess)

        val secondTarget = firstTarget.copy(
            topicId = siblingTopicId,
            topicName = "Gupta Empire"
        )
        val duplicate = UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
            context = context,
            target = secondTarget,
            rawUrl = "https://example.gov.in/resource",
            title = "Duplicate destination"
        )
        assertTrue(duplicate.isFailure)
        assertTrue(duplicate.exceptionOrNull()?.message.orEmpty().contains("already exists"))
    }

    @Test
    fun `09 Large 3GB PDF inspection uses O1 RAM and resumable session plus upload history survive recovery`() = runBlocking {
        val sparsePdf = File.createTempFile("unified_sparse_3gb_", ".pdf", context.cacheDir)
        tempFiles.add(sparsePdf)
        val size3Gb = 3L * 1024L * 1024L * 1024L
        RandomAccessFile(sparsePdf, "rw").use { raf ->
            raf.write("%PDF-1.7\n%3GB Unified Test".toByteArray())
            raf.setLength(size3Gb)
        }

        val subjectTarget = targetFor(ContentLevel.SUBJECT)
        val inspection = UnifiedFileDetector.inspectUri(context, Uri.fromFile(sparsePdf), subjectTarget)
        assertEquals(DetectedFileType.PDF, inspection.detectedType)
        assertTrue("3 GiB sparse PDF must inspect cleanly without loading file to RAM: ${inspection.validationError}", inspection.isValid)
        assertEquals(size3Gb, inspection.sizeBytes)
        assertEquals("1.7", inspection.detectedPdfVersion)

        // Persist & restore resumable Subject-level 3 GB session
        val sessionStore = PdfUploadSessionStore(context)
        val resumeUri = "https://firebasestorage.googleapis.com/v0/b/appsc/o?upload_id=RESUMABLE_3GB_SUBJ"
        val session = PersistedPdfUploadSession(
            sessionId = "session_unified_3gb",
            uploadFingerprint = PdfUploadMetricsCalculator.buildUploadFingerprint(
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = "",
                topicId = "",
                safeFileName = sparsePdf.name,
                sizeBytes = size3Gb
            ),
            appId = testAppId,
            subjectId = testSubjectId,
            unitId = "",
            topicId = "",
            title = "Mega Compendium 3GB",
            fileName = sparsePdf.name,
            contentUriString = Uri.fromFile(sparsePdf).toString(),
            storagePath = "pdf_documents/$testAppId/$testSubjectId/subject/subject_999_${sparsePdf.name}",
            uploadSessionUri = resumeUri,
            expectedSizeBytes = size3Gb,
            bytesTransferred = 1_610_612_736L, // 1.5 GiB
            status = PdfUploadStatus.PAUSED
        )
        sessionStore.saveSession(session)

        val restored = sessionStore.loadSession()
        assertNotNull(restored)
        assertEquals(resumeUri, restored!!.uploadSessionUri)
        assertEquals("", restored.unitId)
        assertEquals("", restored.topicId)
        assertEquals(1_610_612_736L, restored.bytesTransferred)
        assertEquals(PdfUploadStatus.PAUSED, restored.status)

        // Verify upload history persists safely
        UploadHistoryStore.record(
            context,
            UploadHistoryEntry(
                id = "hist_3gb_resume",
                fileName = sparsePdf.name,
                fileSizeBytes = size3Gb,
                contentType = "PDF",
                destinationBreadcrumb = subjectTarget.breadcrumb(),
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = "",
                topicId = "",
                level = "SUBJECT",
                status = "PAUSED",
                summary = "1.50 GB / 3.00 GB uploaded"
            )
        )
        assertEquals(1, UploadHistoryStore.getHistory(context).size)
        assertEquals(size3Gb, UploadHistoryStore.getHistory(context).first().fileSizeBytes)
    }

    // 10. Correct user-facing content synchronization & isolation
    @Test
    fun `10 User-facing PDFs and MCQs synchronize across Subject Unit Topic levels with publish filtering and app isolation`() = runBlocking {
        // Seed Subject, Unit, Topic published PDFs + 1 unpublished draft PDF + 1 other-app PDF
        SampleData.savePdfDocument(
            PdfDocumentModel(
                id = "uni_pdf_sync_subj",
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = "",
                topicId = "",
                title = "Published Subject Guide",
                fileName = "subj.pdf",
                pdfUrl = "https://example.com/subj.pdf",
                isPublished = true
            )
        )
        SampleData.savePdfDocument(
            PdfDocumentModel(
                id = "uni_pdf_sync_draft",
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = "",
                topicId = "",
                title = "Unpublished Subject Draft",
                fileName = "draft.pdf",
                pdfUrl = "https://example.com/draft.pdf",
                isPublished = false
            )
        )
        SampleData.savePdfDocument(
            PdfDocumentModel(
                id = "uni_pdf_sync_unit",
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = testUnitId,
                topicId = "",
                title = "Published Unit Notes",
                fileName = "unit.pdf",
                pdfUrl = "https://example.com/unit.pdf",
                isPublished = true
            )
        )
        SampleData.savePdfDocument(
            PdfDocumentModel(
                id = "uni_pdf_sync_topic",
                appId = testAppId,
                subjectId = testSubjectId,
                unitId = testUnitId,
                topicId = testTopicId,
                title = "Published Topic Notes",
                fileName = "topic.pdf",
                pdfUrl = "https://example.com/topic.pdf",
                isPublished = true
            )
        )
        SampleData.savePdfDocument(
            PdfDocumentModel(
                id = "uni_pdf_other_app",
                appId = otherAppId,
                subjectId = testSubjectId,
                unitId = "",
                topicId = "",
                title = "Other App Guide",
                fileName = "other.pdf",
                pdfUrl = "https://example.com/other.pdf",
                isPublished = true
            )
        )

        // Regular user sees ONLY published PDFs scoped to exact level and appId
        AdminSessionManager.setAdminLoggedIn(context, false)
        val userSubjectPdfs = SampleData.getPdfsForSubject(testAppId, testSubjectId)
        assertEquals(listOf("uni_pdf_sync_subj"), userSubjectPdfs.map { it.id })
        assertEquals(listOf("uni_pdf_sync_unit"), SampleData.getPdfsForUnit(testAppId, testSubjectId, testUnitId).map { it.id })
        assertEquals(listOf("uni_pdf_sync_topic"), SampleData.getPdfsForTopic(testAppId, testSubjectId, testUnitId, testTopicId).map { it.id })

        // Admin sees unpublished drafts too when includeUnpublished = true
        val adminSubjectPdfs = SampleData.getPdfsForSubject(testAppId, testSubjectId, includeUnpublished = true)
        assertTrue(adminSubjectPdfs.any { it.id == "uni_pdf_sync_draft" })

        // Other app isolation
        assertEquals(listOf("uni_pdf_other_app"), SampleData.getPdfsForSubject(otherAppId, testSubjectId).map { it.id })

        // Verify Exam-Wise Content Source Consistency: importing JSON while PDFs are active in testAppId is blocked until controlled migration
        val subjTarget = targetFor(ContentLevel.SUBJECT)
        val unitTarget = targetFor(ContentLevel.UNIT)
        val topicTarget = targetFor(ContentLevel.TOPIC)

        val qJson = { tag: String ->
            """[{"question": "Sync Question $tag?", "options": {"A": "Yes", "B": "No"}, "correctAnswer": "A", "explanation": "Sync check $tag"}]"""
        }

        val subjInspect = UnifiedFileDetector.inspectCandidate("c://s.json", "s.json", "application/json", 120L, qJson("Subj").toByteArray(), qJson("Subj"), subjTarget, emptyList(), SampleData.subjectsState)
        val unitInspect = UnifiedFileDetector.inspectCandidate("c://u.json", "u.json", "application/json", 120L, qJson("Unit").toByteArray(), qJson("Unit"), unitTarget, emptyList(), SampleData.subjectsState)
        val topicInspect = UnifiedFileDetector.inspectCandidate("c://t.json", "t.json", "application/json", 120L, qJson("Topic").toByteArray(), qJson("Topic"), topicTarget, emptyList(), SampleData.subjectsState)

        // Direct mixed import is blocked by Exam-Wise Content Source Consistency
        assertTrue(UnifiedUploadCoordinator.importValidatedJson(context, subjInspect, subjTarget).isFailure)

        // Perform controlled migration from PDF model to JSON model
        val migration = ContentStatisticsEngine.migrateExamContentSourceModel(
            appId = testAppId,
            targetModel = com.example.model.ExamContentSourceModel.JSON,
            confirmClearExistingContent = true
        )
        assertTrue(migration.migratedSuccess)

        assertTrue(UnifiedUploadCoordinator.importValidatedJson(context, subjInspect, subjTarget).isSuccess)
        assertTrue(UnifiedUploadCoordinator.importValidatedJson(context, unitInspect, unitTarget).isSuccess)
        assertTrue(UnifiedUploadCoordinator.importValidatedJson(context, topicInspect, topicTarget).isSuccess)

        assertEquals(3, SampleData.getQuestionsCountForSubject(testSubjectId, testAppId))
        assertEquals(2, SampleData.getQuestionsCountForUnit(testSubjectId, testUnitId, testAppId))
        assertEquals(1, SampleData.getQuestionsCountForTopic(testSubjectId, testUnitId, testTopicId, testAppId))
        assertEquals(0, SampleData.getQuestionsCountForSubject(testSubjectId, otherAppId))

        val topicPractice = SampleData.getQuestionsForPractice(testSubjectId, testUnitId, testTopicId, "", testAppId)
        assertEquals(1, topicPractice.size)
        assertTrue(topicPractice.first().questionText.contains("Sync Question Topic"))
    }
}
