package com.example.model

import java.util.UUID

enum class ExamCategory(val label: String) {
    PRELIMS("Prelims"),
    MAINS("Mains"),
    GENERAL("General")
}

enum class PdfDocumentType(val storageKey: String, val displayName: String, val shortLabel: String) {
    QUESTION_PAPER("QUESTION_PAPER", "Question Paper PDF", "Q-Paper"),
    ANSWER_KEY("ANSWER_KEY", "Answer Key PDF", "Key"),
    EXPLANATIONS("EXPLANATIONS", "Detailed Explanations PDF", "Explanations"),
    OMR_SHEET("OMR_SHEET", "OMR Practice Sheet PDF", "OMR Sheet")
}

data class SectionAttemptStat(
    val sectionId: String,
    val sectionName: String,
    val totalQuestions: Int,
    val attempted: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val positiveMarksPerQ: Double,
    val negativeMarksPerQ: Double,
    val positiveMarksEarned: Double,
    val negativeMarksDeducted: Double,
    val netScore: Double,
    val maxMarks: Double,
    val accuracyPercentage: Double,
    val timeSpentSeconds: Int = 0
)

data class TopicScoreBreakdown(
    val topicId: String,
    val topicName: String,
    val subjectName: String,
    val total: Int,
    val attempted: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val accuracyPercentage: Double,
    val netScore: Double
)

data class PaperEvaluationResult(
    val totalQuestions: Int,
    val attempted: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val markedForReviewCount: Int,
    val positiveMarksEarned: Double,
    val negativeMarksDeducted: Double,
    val netScore: Double,
    val maxMarks: Double,
    val scorePercentage: Double,
    val accuracyPercentage: Double,
    val totalTimeSeconds: Int,
    val sectionStats: List<SectionAttemptStat>,
    val topicStats: List<TopicScoreBreakdown>,
    val strengthAreas: List<String>,
    val weaknessAreas: List<String>,
    val perQuestionMarks: Map<String, Double>
)

data class QuestionFilterCriteria(
    val difficulty: String = "Mixed",
    val language: String = "All",
    val attemptedFilter: String = "All", // "All", "Unattempted Only", "Previously Attempted"
    val bookmarkedOnly: Boolean = false,
    val uploadBatchId: String = "",
    val searchQuery: String = ""
)

data class PaperQualityReport(
    val totalSections: Int,
    val totalQuestions: Int,
    val totalDurationMinutes: Int,
    val maximumMarks: Double,
    val duplicateQuestionIds: List<String> = emptyList(),
    val missingExplanationQuestionIds: List<String> = emptyList(),
    val unmappedQuestionCount: Int = 0,
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val isReady: Boolean get() = errors.isEmpty() && duplicateQuestionIds.isEmpty() && totalQuestions > 0
}

data class ExamConfiguration(
    val configurationId: String = UUID.randomUUID().toString(),
    val ownerUid: String = "",
    val tenantId: String = "",
    val appId: String,
    val title: String,
    val examCategory: String = ExamCategory.PRELIMS.label,
    val testMode: MockTestMode = MockTestMode.FULL_LENGTH,
    val examMode: String = "REAL_EXAM",
    val sections: List<CustomMockTestSection> = emptyList(),
    val subjectConfigs: List<SubjectQuestionConfig> = emptyList(),
    val totalQuestions: Int = 0,
    val durationMinutes: Int = 90,
    val positiveMarks: Double = 1.0,
    val negativeMarks: Double = 0.33,
    val difficulty: String = "Mixed",
    val selectionMode: String = "Balanced",
    val questionOrderRandomized: Boolean = true,
    val answerOptionRandomized: Boolean = false,
    val sectionTimersEnabled: Boolean = false,
    val lockSectionsOnExpiry: Boolean = false,
    val autoAdvanceSectionsOnExpiry: Boolean = false,
    val allowPreviouslyUsedQuestions: Boolean = false,
    val templateId: String? = null,
    val latestPaperVersion: Int = 1,
    val isDraft: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ExamTemplate(
    val id: String = UUID.randomUUID().toString(),
    val ownerUid: String = "",
    val tenantId: String = "",
    val appId: String = "",
    val templateName: String,
    val description: String = "",
    val examCategory: String = ExamCategory.PRELIMS.label,
    val testMode: MockTestMode = MockTestMode.FULL_LENGTH,
    val sections: List<CustomMockTestSection> = emptyList(),
    val subjectConfigs: List<SubjectQuestionConfig> = emptyList(),
    val positiveMarks: Double = 1.0,
    val negativeMarks: Double = 0.33,
    val durationMinutes: Int = 90,
    val totalQuestions: Int = 100,
    val sectionTimersEnabled: Boolean = false,
    val lockSectionsOnExpiry: Boolean = false,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class PdfExportRecord(
    val exportId: String = UUID.randomUUID().toString(),
    val ownerUid: String = "",
    val tenantId: String = "",
    val appId: String = "",
    val paperId: String,
    val paperTitle: String = "",
    val paperVersion: Int = 1,
    val documentType: String, // "QUESTION_PAPER", "ANSWER_KEY", "EXPLANATIONS", "OMR_SHEET"
    val title: String,
    val filePath: String = "",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
