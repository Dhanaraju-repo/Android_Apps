package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.CustomMockTestSection
import com.example.model.GeneratedMockTest
import com.example.model.PdfDocumentType
import com.example.model.PdfExportRecord
import com.example.model.Question
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Generates real printable A4 PDF examination documents using Android PdfDocument:
 * 1. Question Paper PDF (no answers exposed)
 * 2. Answer Key PDF (clean Q -> Option key + text mapping)
 * 3. Detailed Explanations PDF (handles missing explanations honestly)
 * 4. OMR Practice Sheet PDF (includes explicit non-optical printable practice sheet disclaimer)
 */
object ExamPaperPdfGenerator {
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN_LEFT = 42f
    private const val MARGIN_RIGHT = 42f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_WIDTH = (A4_WIDTH - MARGIN_LEFT - MARGIN_RIGHT).toInt()

    fun orderedOptionEntries(question: Question): List<Pair<String, String>> {
        val standardKeys = listOf("A", "B", "C", "D", "E")
        val ordered = mutableListOf<Pair<String, String>>()
        standardKeys.forEach { key ->
            question.options[key]?.takeIf { it.isNotBlank() }?.let { ordered.add(key to it) }
        }
        question.options.forEach { (key, value) ->
            if (key !in standardKeys && value.isNotBlank()) ordered.add(key to value)
        }
        return ordered
    }

    fun buildDocumentPreviewText(test: GeneratedMockTest, documentType: String): String {
        val sb = StringBuilder()
        val typeEnum = PdfDocumentType.values().find { it.storageKey.equals(documentType, true) }
            ?: PdfDocumentType.QUESTION_PAPER
        val formattedDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(test.createdAt))

        sb.appendLine("====================================================")
        sb.appendLine("EXAM PAPER STUDIO — ${typeEnum.displayName.uppercase(Locale.US)}")
        sb.appendLine("Title: ${test.title} (Version v${test.paperVersion})")
        sb.appendLine("Category: ${test.examType} | Mode: ${test.testMode.displayName}")
        sb.appendLine("Questions: ${test.totalQuestions} | Max Marks: ${"%.2f".format(Locale.US, test.totalMarks)} | Duration: ${test.durationMinutes} mins")
        sb.appendLine("Generated: $formattedDate")
        sb.appendLine("====================================================")
        sb.appendLine()

        val sectionForQuestion = resolveOrderedQuestionsWithSections(test)

        when (typeEnum) {
            PdfDocumentType.QUESTION_PAPER -> {
                sb.appendLine("GENERAL INSTRUCTIONS:")
                sb.appendLine("1. Attempt questions carefully within the allotted time (${test.durationMinutes} minutes).")
                if (test.customSections.isEmpty()) {
                    sb.appendLine("2. Marking Scheme: +${test.positiveMarks} for correct, -${test.negativeMarks} for incorrect.")
                } else {
                    sb.appendLine("2. Section-wise Marking & Duration:")
                    test.customSections.forEachIndexed { i, sec ->
                        sb.appendLine("   • Section ${i + 1}: ${sec.name} — ${sec.requestedQuestions} Qs | ${sec.durationMinutes} min | +${sec.positiveMarks} / -${sec.negativeMarks}")
                        if (sec.instructions.isNotBlank()) {
                            sb.appendLine("     Note: ${sec.instructions}")
                        }
                    }
                }
                sb.appendLine()

                var currentSectionId: String? = null
                sectionForQuestion.forEachIndexed { index, (sec, q) ->
                    if (sec != null && sec.id != currentSectionId) {
                        currentSectionId = sec.id
                        sb.appendLine("--- SECTION: ${sec.name.uppercase(Locale.US)} (+${sec.positiveMarks} / -${sec.negativeMarks}, ${sec.durationMinutes} mins) ---")
                        if (sec.instructions.isNotBlank()) sb.appendLine("Instructions: ${sec.instructions}")
                        sb.appendLine()
                    }
                    sb.appendLine("Q.${index + 1}) ${q.questionText}")
                    orderedOptionEntries(q).forEach { (key, text) ->
                        sb.appendLine("   ($key) $text")
                    }
                    sb.appendLine()
                }
            }

            PdfDocumentType.ANSWER_KEY -> {
                sb.appendLine("OFFICIAL ANSWER KEY (Paper Version v${test.paperVersion})")
                sb.appendLine()
                var currentSectionId: String? = null
                sectionForQuestion.forEachIndexed { index, (sec, q) ->
                    if (sec != null && sec.id != currentSectionId) {
                        currentSectionId = sec.id
                        sb.appendLine("[ ${sec.name} ]")
                    }
                    val ansText = q.options[q.correctOption] ?: ""
                    val suffix = if (ansText.isNotBlank()) " — $ansText" else ""
                    sb.appendLine("Q.${index + 1}: Option ${q.correctOption}$suffix")
                }
            }

            PdfDocumentType.EXPLANATIONS -> {
                sb.appendLine("DETAILED SOLUTIONS & EXPLANATIONS")
                sb.appendLine()
                var currentSectionId: String? = null
                sectionForQuestion.forEachIndexed { index, (sec, q) ->
                    if (sec != null && sec.id != currentSectionId) {
                        currentSectionId = sec.id
                        sb.appendLine("=== SECTION: ${sec.name} ===")
                    }
                    val ansText = q.options[q.correctOption] ?: ""
                    sb.appendLine("Q.${index + 1}) ${q.questionText}")
                    sb.appendLine("Correct Option: ${q.correctOption}${if (ansText.isNotBlank()) " ($ansText)" else ""}")
                    val expl = q.explanation?.takeIf { it.isNotBlank() }
                        ?: "Explanation not provided in Question Bank."
                    sb.appendLine("Explanation: $expl")
                    sb.appendLine()
                }
            }

            PdfDocumentType.OMR_SHEET -> {
                sb.appendLine("PRINTABLE PRACTICE RESPONSE SHEET (OMR-STYLE)")
                sb.appendLine("DISCLAIMER: Printable practice sheet for manual self-checking only — NOT optically/machine-scannable.")
                sb.appendLine("Candidate Name: ____________________________   Roll No / Date: ________________")
                sb.appendLine()
                var currentSectionId: String? = null
                sectionForQuestion.forEachIndexed { index, (sec, q) ->
                    if (sec != null && sec.id != currentSectionId) {
                        currentSectionId = sec.id
                        sb.appendLine("[ ${sec.name} ]")
                    }
                    val keys = orderedOptionEntries(q).map { it.first }.ifEmpty { listOf("A", "B", "C", "D") }
                    val bubbles = keys.joinToString("   ") { "( $it )" }
                    sb.appendLine("Q.${String.format(Locale.US, "%03d", index + 1)}:   $bubbles")
                }
            }
        }
        return sb.toString()
    }

    private fun resolveOrderedQuestionsWithSections(test: GeneratedMockTest): List<Pair<CustomMockTestSection?, Question>> {
        if (test.customSections.isEmpty()) {
            return test.questions.map { null to it }
        }
        val questionById = test.questions.associateBy { it.id }
        val result = mutableListOf<Pair<CustomMockTestSection?, Question>>()
        val placedIds = mutableSetOf<String>()

        test.customSections.forEach { sec ->
            val ids = test.sectionQuestionIds[sec.id].orEmpty().ifEmpty { sec.allocatedQuestionIds }
            ids.forEach { qId ->
                val q = questionById[qId]
                if (q != null && placedIds.add(q.id)) {
                    result.add(sec to q)
                }
            }
        }
        test.questions.forEach { q ->
            if (placedIds.add(q.id)) {
                result.add(test.resolveSectionForQuestion(q.id) to q)
            }
        }
        return result
    }

    /**
     * Writes an authentic multi-page A4 PDF file to cacheDir/exam_pdfs and returns the File + PdfExportRecord.
     */
    fun generateA4PdfFile(
        context: Context,
        test: GeneratedMockTest,
        documentType: PdfDocumentType,
        ownerUid: String = "",
        tenantId: String = ""
    ): Pair<File, PdfExportRecord> {
        val dir = File(context.cacheDir, "exam_pdfs").apply { if (!exists()) mkdirs() }
        val sanitizedTitle = test.title
            .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
            .trim('_')
            .take(36)
            .ifBlank { "Exam_Paper" }
        val fileName = "${sanitizedTitle}_v${test.paperVersion}_${documentType.storageKey}_${System.currentTimeMillis()}.pdf"
        val outFile = File(dir, fileName)

        val pdfDocument = PdfDocument()
        try {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0D5C46")
                textSize = 15f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1f
            }
            val bubbleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                style = Paint.Style.STROKE
                strokeWidth = 1.1f
            }

            var pageNumber = 1
            var currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
            var canvas: Canvas = currentPage.canvas
            var cursorY = MARGIN_TOP

            fun drawPageFooter(c: Canvas, pageNum: Int) {
                val footerY = A4_HEIGHT - 22f
                c.drawLine(MARGIN_LEFT, footerY - 12f, A4_WIDTH - MARGIN_RIGHT, footerY - 12f, dividerPaint)
                c.drawText("${test.title} • v${test.paperVersion} • ${documentType.displayName}", MARGIN_LEFT, footerY, mutedPaint)
                val pageLabel = "Page $pageNum"
                val w = mutedPaint.measureText(pageLabel)
                c.drawText(pageLabel, A4_WIDTH - MARGIN_RIGHT - w, footerY, mutedPaint)
            }

            fun startNewPage() {
                drawPageFooter(canvas, pageNumber)
                pdfDocument.finishPage(currentPage)
                pageNumber++
                currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
                canvas = currentPage.canvas
                cursorY = MARGIN_TOP
            }

            fun ensureSpace(neededHeight: Float) {
                if (cursorY + neededHeight > A4_HEIGHT - MARGIN_BOTTOM) {
                    startNewPage()
                }
            }

            fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f, extraBottomSpacing: Float = 4f) {
                val availWidth = (CONTENT_WIDTH - indent.toInt()).coerceAtLeast(100)
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, availWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2.5f, 1.0f)
                    .build()
                ensureSpace(layout.height.toFloat() + extraBottomSpacing)
                canvas.save()
                canvas.translate(MARGIN_LEFT + indent, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += layout.height.toFloat() + extraBottomSpacing
            }

            // Cover / Document Masthead on Page 1
            drawWrappedText(test.title.ifBlank { "Custom Examination Paper" }, titlePaint, extraBottomSpacing = 3f)
            drawWrappedText(
                "${documentType.displayName}  |  Category: ${test.examType}  |  Version v${test.paperVersion}  |  Questions: ${test.totalQuestions}  |  Max Marks: ${"%.1f".format(Locale.US, test.totalMarks)}  |  Duration: ${test.durationMinutes} min",
                subHeaderPaint,
                extraBottomSpacing = 6f
            )
            canvas.drawLine(MARGIN_LEFT, cursorY, A4_WIDTH - MARGIN_RIGHT, cursorY, dividerPaint)
            cursorY += 10f

            val orderedPairs = resolveOrderedQuestionsWithSections(test)

            when (documentType) {
                PdfDocumentType.QUESTION_PAPER -> {
                    drawWrappedText("General Instructions:", sectionPaint, extraBottomSpacing = 3f)
                    if (test.customSections.isEmpty()) {
                        drawWrappedText(
                            "All ${test.totalQuestions} questions carry +${test.positiveMarks} marks for a correct answer and -${test.negativeMarks} penalty for an incorrect response.",
                            subHeaderPaint,
                            indent = 8f,
                            extraBottomSpacing = 8f
                        )
                    } else {
                        test.customSections.forEachIndexed { idx, sec ->
                            val inst = if (sec.instructions.isNotBlank()) " — ${sec.instructions}" else ""
                            drawWrappedText(
                                "Section ${idx + 1}: ${sec.name} (${sec.requestedQuestions} Qs, ${sec.durationMinutes} mins, +${sec.positiveMarks}/-${sec.negativeMarks})$inst",
                                subHeaderPaint,
                                indent = 8f,
                                extraBottomSpacing = 3f
                            )
                        }
                        cursorY += 6f
                    }

                    var activeSecId: String? = null
                    orderedPairs.forEachIndexed { index, (sec, q) ->
                        if (sec != null && sec.id != activeSecId) {
                            activeSecId = sec.id
                            ensureSpace(34f)
                            canvas.drawLine(MARGIN_LEFT, cursorY, A4_WIDTH - MARGIN_RIGHT, cursorY, dividerPaint)
                            cursorY += 8f
                            drawWrappedText(
                                "SECTION: ${sec.name.uppercase(Locale.US)}  (+${sec.positiveMarks} / -${sec.negativeMarks} • ${sec.durationMinutes} mins)",
                                sectionPaint,
                                extraBottomSpacing = 6f
                            )
                        }
                        drawWrappedText("Q.${index + 1}. ${q.questionText}", boldBodyPaint, extraBottomSpacing = 3f)
                        orderedOptionEntries(q).forEach { (key, optText) ->
                            drawWrappedText("($key) $optText", bodyPaint, indent = 14f, extraBottomSpacing = 2.5f)
                        }
                        cursorY += 6f
                    }
                }

                PdfDocumentType.ANSWER_KEY -> {
                    drawWrappedText("Official Answer Key — Verify against Question numbers below:", sectionPaint, extraBottomSpacing = 8f)
                    var activeSecId: String? = null
                    orderedPairs.forEachIndexed { index, (sec, q) ->
                        if (sec != null && sec.id != activeSecId) {
                            activeSecId = sec.id
                            drawWrappedText("Section: ${sec.name}", sectionPaint, extraBottomSpacing = 4f)
                        }
                        val optText = q.options[q.correctOption] ?: ""
                        drawWrappedText(
                            "Q.${index + 1}  →  Option ${q.correctOption}${if (optText.isNotBlank()) "  ($optText)" else ""}",
                            bodyPaint,
                            indent = 8f,
                            extraBottomSpacing = 3.5f
                        )
                    }
                }

                PdfDocumentType.EXPLANATIONS -> {
                    drawWrappedText("Detailed Explanations & Solution Notes:", sectionPaint, extraBottomSpacing = 8f)
                    var activeSecId: String? = null
                    orderedPairs.forEachIndexed { index, (sec, q) ->
                        if (sec != null && sec.id != activeSecId) {
                            activeSecId = sec.id
                            drawWrappedText("SECTION: ${sec.name}", sectionPaint, extraBottomSpacing = 6f)
                        }
                        val optText = q.options[q.correctOption] ?: ""
                        drawWrappedText("Q.${index + 1}. ${q.questionText}", boldBodyPaint, extraBottomSpacing = 2f)
                        drawWrappedText(
                            "Answer: Option ${q.correctOption}${if (optText.isNotBlank()) " — $optText" else ""}",
                            sectionPaint,
                            indent = 10f,
                            extraBottomSpacing = 2f
                        )
                        val expl = q.explanation?.takeIf { it.isNotBlank() }
                            ?: "Explanation not provided in Question Bank."
                        drawWrappedText("Explanation: $expl", bodyPaint, indent = 10f, extraBottomSpacing = 8f)
                    }
                }

                PdfDocumentType.OMR_SHEET -> {
                    drawWrappedText(
                        "Printable Practice Response Sheet (NOT optically/machine-scannable — for manual practice only).",
                        mutedPaint,
                        extraBottomSpacing = 6f
                    )
                    drawWrappedText(
                        "Candidate Name: ____________________________   Roll / ID: ________________   Date: ____________",
                        bodyPaint,
                        extraBottomSpacing = 10f
                    )
                    var activeSecId: String? = null
                    orderedPairs.forEachIndexed { index, (sec, q) ->
                        if (sec != null && sec.id != activeSecId) {
                            activeSecId = sec.id
                            drawWrappedText("Section: ${sec.name}", sectionPaint, extraBottomSpacing = 4f)
                        }
                        val keys = orderedOptionEntries(q).map { it.first }.ifEmpty { listOf("A", "B", "C", "D") }
                        ensureSpace(22f)
                        val rowY = cursorY + 13f
                        canvas.drawText(String.format(Locale.US, "Q.%03d", index + 1), MARGIN_LEFT + 6f, rowY, boldBodyPaint)
                        var bx = MARGIN_LEFT + 66f
                        keys.forEach { key ->
                            canvas.drawCircle(bx + 8f, rowY - 3.5f, 8.5f, bubbleStrokePaint)
                            val kw = bodyPaint.measureText(key)
                            canvas.drawText(key, bx + 8f - (kw / 2f), rowY, bodyPaint)
                            bx += 36f
                        }
                        cursorY += 22f
                    }
                }
            }

            drawPageFooter(canvas, pageNumber)
            pdfDocument.finishPage(currentPage)

            FileOutputStream(outFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
        } finally {
            pdfDocument.close()
        }

        val record = PdfExportRecord(
            exportId = UUID.randomUUID().toString(),
            ownerUid = ownerUid,
            tenantId = tenantId,
            appId = test.appId,
            paperId = test.id,
            paperTitle = test.title,
            paperVersion = test.paperVersion,
            documentType = documentType.storageKey,
            title = "${test.title} — ${documentType.displayName}",
            filePath = outFile.absolutePath,
            fileName = fileName,
            fileSizeBytes = outFile.length(),
            createdAt = System.currentTimeMillis()
        )
        return outFile to record
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun sharePdfFile(context: Context, file: File, documentTitle: String) {
        val uri = getShareUri(context, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, documentTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share $documentTitle"))
    }

    fun openPdfFile(context: Context, file: File, documentTitle: String) {
        val uri = getShareUri(context, file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(viewIntent, "Open $documentTitle"))
        } catch (_: Exception) {
            sharePdfFile(context, file, documentTitle)
        }
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }
}
