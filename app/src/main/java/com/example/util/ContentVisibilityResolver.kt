package com.example.util

import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel

/**
 * The three independent learning content formats that can coexist simultaneously
 * under any Subject, Unit, or Topic.
 */
enum class LearningContentFormat(val displayName: String, val shortLabel: String) {
    MCQ("MCQ Practice Content", "MCQ"),
    THEORY("Theory Learning Content", "Theory"),
    PDF("PDF Study Materials", "PDF")
}

/**
 * Independent state of one content format at a given hierarchy level.
 * Student visibility strictly requires: isEnabled && isPublished && hasContent.
 */
data class FormatAvailabilityState(
    val format: LearningContentFormat,
    val isEnabled: Boolean,
    val isPublished: Boolean,
    val hasContent: Boolean,
    val itemCount: Int = 0
) {
    val isVisibleToStudents: Boolean
        get() = isEnabled && isPublished && hasContent

    val studentBlockedReason: String
        get() = when {
            !isEnabled -> "${format.displayName} is currently hidden by the administrator."
            !isPublished -> "${format.displayName} is saved as a draft and not published yet."
            !hasContent -> "No ${format.displayName.lowercase()} is available yet."
            else -> ""
        }
}

/**
 * Resolved multi-format visibility snapshot for a Subject, Unit, or Topic.
 * Supports all 8 on/off combinations of (showMcq, showTheory, showPdf).
 */
data class ResolvedEntityContentVisibility(
    val mcq: FormatAvailabilityState,
    val theory: FormatAvailabilityState,
    val pdf: FormatAvailabilityState
) {
    val visibleFormats: List<LearningContentFormat>
        get() = buildList {
            if (mcq.isVisibleToStudents) add(LearningContentFormat.MCQ)
            if (theory.isVisibleToStudents) add(LearningContentFormat.THEORY)
            if (pdf.isVisibleToStudents) add(LearningContentFormat.PDF)
        }

    val enabledFormats: List<LearningContentFormat>
        get() = buildList {
            if (mcq.isEnabled) add(LearningContentFormat.MCQ)
            if (theory.isEnabled) add(LearningContentFormat.THEORY)
            if (pdf.isEnabled) add(LearningContentFormat.PDF)
        }

    val hasAnyVisibleContent: Boolean
        get() = visibleFormats.isNotEmpty()

    val areAllFormatsDisabled: Boolean
        get() = !mcq.isEnabled && !theory.isEnabled && !pdf.isEnabled

    /**
     * Compact 3-bit code representing the 8 toggle states: (MCQ)(Theory)(PDF).
     */
    fun combinationCode(): String {
        return "${if (mcq.isEnabled) '1' else '0'}${if (theory.isEnabled) '1' else '0'}${if (pdf.isEnabled) '1' else '0'}"
    }

    /**
     * Human-readable description of the active visibility combination.
     */
    fun combinationLabel(): String = when (combinationCode()) {
        "111" -> "All 3 Enabled (MCQ + Theory + PDF)"
        "110" -> "MCQ + Theory Only"
        "101" -> "MCQ + PDF Only"
        "011" -> "Theory + PDF Only"
        "100" -> "MCQ Only"
        "010" -> "Theory Only"
        "001" -> "PDF Only"
        else -> "All Formats Hidden"
    }

    fun stateFor(format: LearningContentFormat): FormatAvailabilityState = when (format) {
        LearningContentFormat.MCQ -> mcq
        LearningContentFormat.THEORY -> theory
        LearningContentFormat.PDF -> pdf
    }

    fun canStudentAccess(format: LearningContentFormat): Boolean =
        stateFor(format).isVisibleToStudents

    fun unavailableReason(format: LearningContentFormat): String =
        stateFor(format).studentBlockedReason

    /**
     * Returns only student-facing tabs that are enabled, published, and non-empty.
     * Never injects an empty fallback tab when all three formats are unavailable.
     */
    fun visibleTabs(hasSubtopics: Boolean): List<String> = buildList {
        if (mcq.isVisibleToStudents) {
            add("SETS")
            if (hasSubtopics) add("SUBTOPICS")
        }
        if (theory.isVisibleToStudents) {
            add("THEORY")
        }
        if (pdf.isVisibleToStudents) {
            add("PDF")
        }
    }

    /**
     * Returns a clear student-facing empty-state message when no format is visible.
     */
    fun unavailableMessage(): String = when {
        areAllFormatsDisabled -> "Learning content for this section is currently hidden by the administrator."
        enabledFormats.any { !stateFor(it).isPublished && stateFor(it).hasContent } ->
            "Content for this section is currently in draft review and will be available once published."
        else -> "No published learning content is available for this section yet."
    }
}

/**
 * Single source of truth for resolving independent multi-format visibility
 * across Subject → Unit → Topic without coupling availability, publishing, or visibility.
 */
object ContentVisibilityResolver {

    val allEightCombinations: List<Triple<Boolean, Boolean, Boolean>> = listOf(
        Triple(true, true, true),
        Triple(true, true, false),
        Triple(true, false, true),
        Triple(false, true, true),
        Triple(true, false, false),
        Triple(false, true, false),
        Triple(false, false, true),
        Triple(false, false, false)
    )

    fun hasManualTheory(
        theoryTitle: String,
        theoryUrl: String,
        theoryContent: String,
        theoryLocalizedContents: Map<String, String> = emptyMap(),
        notesContent: String? = null
    ): Boolean {
        return theoryTitle.isNotBlank() ||
            theoryUrl.isNotBlank() ||
            theoryContent.isNotBlank() ||
            !notesContent.isNullOrBlank() ||
            theoryLocalizedContents.values.any { it.isNotBlank() }
    }

    /**
     * Resolves localized theory body with clean English fallback while preserving
     * mother-tongue reading mode.
     */
    fun resolveLocalizedTheoryText(
        languageCode: String,
        englishContent: String,
        localizedContents: Map<String, String>,
        notesFallback: String? = null
    ): String {
        val norm = com.example.model.normalizeTranslationLanguageCode(languageCode)
        val localized = localizedContents[norm]?.trim().orEmpty()
        if (norm != "en" && localized.isNotBlank()) return localized
        return englishContent.trim()
            .ifBlank { localizedContents["en"]?.trim().orEmpty() }
            .ifBlank { notesFallback?.trim().orEmpty() }
    }

    /**
     * Pure JVM-testable resolver applying Subject → Unit → Topic inheritance.
     */
    fun resolve(
        showMcq: Boolean,
        showTheory: Boolean,
        showPdf: Boolean,
        mcqPublished: Boolean,
        theoryPublished: Boolean,
        pdfPublished: Boolean,
        mcqCount: Int,
        theoryCount: Int,
        pdfCount: Int
    ): ResolvedEntityContentVisibility {
        return ResolvedEntityContentVisibility(
            mcq = FormatAvailabilityState(
                format = LearningContentFormat.MCQ,
                isEnabled = showMcq,
                isPublished = mcqPublished,
                hasContent = mcqCount > 0,
                itemCount = mcqCount
            ),
            theory = FormatAvailabilityState(
                format = LearningContentFormat.THEORY,
                isEnabled = showTheory,
                isPublished = theoryPublished,
                hasContent = theoryCount > 0,
                itemCount = theoryCount
            ),
            pdf = FormatAvailabilityState(
                format = LearningContentFormat.PDF,
                isEnabled = showPdf,
                isPublished = pdfPublished,
                hasContent = pdfCount > 0,
                itemCount = pdfCount
            )
        )
    }

    fun resolveForSubject(
        subject: Subject,
        mcqCount: Int,
        theoryUrlCount: Int,
        pdfCount: Int
    ): ResolvedEntityContentVisibility {
        val manualTheory = if (hasManualTheory(
                theoryTitle = subject.theoryTitle,
                theoryUrl = subject.theoryUrl,
                theoryContent = subject.theoryContent,
                theoryLocalizedContents = subject.theoryLocalizedContents
            )
        ) 1 else 0
        return resolve(
            showMcq = subject.showMcq,
            showTheory = subject.showTheory,
            showPdf = subject.showPdf,
            mcqPublished = subject.mcqPublished,
            theoryPublished = subject.theoryPublished,
            pdfPublished = subject.pdfPublished,
            mcqCount = mcqCount,
            theoryCount = theoryUrlCount + manualTheory,
            pdfCount = pdfCount
        )
    }

    fun resolveForUnit(
        subject: Subject,
        unit: UnitModel,
        mcqCount: Int,
        theoryUrlCount: Int,
        pdfCount: Int
    ): ResolvedEntityContentVisibility {
        val manualTheory = if (hasManualTheory(
                theoryTitle = unit.theoryTitle,
                theoryUrl = unit.theoryUrl,
                theoryContent = unit.theoryContent,
                theoryLocalizedContents = unit.theoryLocalizedContents
            )
        ) 1 else 0
        return resolve(
            showMcq = subject.showMcq && unit.showMcq,
            showTheory = subject.showTheory && unit.showTheory,
            showPdf = subject.showPdf && unit.showPdf,
            mcqPublished = subject.mcqPublished && unit.mcqPublished,
            theoryPublished = subject.theoryPublished && unit.theoryPublished,
            pdfPublished = subject.pdfPublished && unit.pdfPublished,
            mcqCount = mcqCount,
            theoryCount = theoryUrlCount + manualTheory,
            pdfCount = pdfCount
        )
    }

    fun resolveForTopic(
        subject: Subject?,
        unit: UnitModel?,
        topic: TopicModel,
        mcqCount: Int,
        theoryUrlCount: Int,
        pdfCount: Int
    ): ResolvedEntityContentVisibility {
        val manualTheory = if (hasManualTheory(
                theoryTitle = topic.theoryTitle,
                theoryUrl = topic.theoryUrl,
                theoryContent = topic.theoryContent,
                theoryLocalizedContents = topic.theoryLocalizedContents,
                notesContent = topic.notesContent
            )
        ) 1 else 0
        return resolve(
            showMcq = (subject?.showMcq ?: true) && (unit?.showMcq ?: true) && topic.showMcq,
            showTheory = (subject?.showTheory ?: true) && (unit?.showTheory ?: true) && topic.showTheory,
            showPdf = (subject?.showPdf ?: true) && (unit?.showPdf ?: true) && topic.showPdf,
            mcqPublished = (subject?.mcqPublished ?: true) && (unit?.mcqPublished ?: true) && topic.mcqPublished,
            theoryPublished = (subject?.theoryPublished ?: true) && (unit?.theoryPublished ?: true) && topic.theoryPublished,
            pdfPublished = (subject?.pdfPublished ?: true) && (unit?.pdfPublished ?: true) && topic.pdfPublished,
            mcqCount = mcqCount,
            theoryCount = theoryUrlCount + manualTheory,
            pdfCount = pdfCount
        )
    }

    /**
     * Checks whether a student may directly open a format (e.g., via deep link or direct route).
     * Admins bypass visibility/draft gates so they can preview any combination safely.
     */
    fun canAccessFormat(
        isAdmin: Boolean,
        subject: Subject?,
        unit: UnitModel?,
        topic: TopicModel?,
        format: LearningContentFormat,
        itemPublished: Boolean = true
    ): Boolean {
        if (isAdmin) return true
        val showEnabled = when (format) {
            LearningContentFormat.MCQ ->
                (subject?.showMcq ?: true) && (unit?.showMcq ?: true) && (topic?.showMcq ?: true)
            LearningContentFormat.THEORY ->
                (subject?.showTheory ?: true) && (unit?.showTheory ?: true) && (topic?.showTheory ?: true)
            LearningContentFormat.PDF ->
                (subject?.showPdf ?: true) && (unit?.showPdf ?: true) && (topic?.showPdf ?: true)
        }
        val scopePublished = when (format) {
            LearningContentFormat.MCQ ->
                (subject?.mcqPublished ?: true) && (unit?.mcqPublished ?: true) && (topic?.mcqPublished ?: true)
            LearningContentFormat.THEORY ->
                (subject?.theoryPublished ?: true) && (unit?.theoryPublished ?: true) && (topic?.theoryPublished ?: true)
            LearningContentFormat.PDF ->
                (subject?.pdfPublished ?: true) && (unit?.pdfPublished ?: true) && (topic?.pdfPublished ?: true)
        }
        return showEnabled && scopePublished && itemPublished
    }
}
