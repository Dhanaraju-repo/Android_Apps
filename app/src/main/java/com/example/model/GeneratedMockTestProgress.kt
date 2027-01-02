package com.example.model

internal fun GeneratedMockTest.withPausedProgress(
    currentIndex: Int,
    remainingSeconds: Int,
    timeTakenSeconds: Int,
    markedForReview: Set<String>,
    skippedQuestions: Set<String>,
    userAnswers: Map<String, String>
): GeneratedMockTest = copy(
    currentIndex = currentIndex,
    remainingSeconds = remainingSeconds,
    timeTakenSeconds = timeTakenSeconds,
    markedForReview = markedForReview,
    skippedQuestions = skippedQuestions,
    userAnswers = userAnswers
)
