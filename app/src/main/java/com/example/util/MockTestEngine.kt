package com.example.util

import com.example.model.CustomMockTestSection
import com.example.model.GeneratedMockTest
import com.example.model.MockTestMode
import com.example.model.Question
import com.example.model.SubjectQuestionConfig
import com.example.model.PaperQualityReport
import com.example.model.ExamTemplate
import com.example.model.MonthlyCurrentAffairsModel
import java.util.UUID

object MockTestEngine {
    const val MAX_SECTIONS_LIMIT = 10

    fun getExamPatternMarkingScheme(examCategoryOrType: String, appId: String): Pair<Double, Double> {
        val cleanApp = appId.lowercase()
        val cleanExam = examCategoryOrType.lowercase()
        return when {
            cleanExam.contains("ssc") || cleanApp.contains("ssc") -> Pair(2.0, 0.50)
            cleanExam.contains("upsc") || cleanApp.contains("upsc") -> Pair(2.0, 0.66)
            cleanExam.contains("bank") || cleanExam.contains("ibps") || cleanExam.contains("sbi") || cleanApp.contains("bank") -> Pair(1.0, 0.25)
            cleanExam.contains("railway") || cleanExam.contains("rrb") || cleanApp.contains("rrb") -> Pair(1.0, 0.33)
            else -> Pair(1.0, 0.33)
        }
    }

    data class ValidationIssue(
        val sourceName: String,
        val requested: Int,
        val available: Int,
        val shortage: Int,
        val detailMessage: String = "",
        val sectionId: String? = null
    )

    data class EngineValidationResult(
        val isValid: Boolean,
        val totalAvailable: Int = 0,
        val totalRequested: Int = 0,
        val issues: List<ValidationIssue> = emptyList()
    )

    data class CustomSectionAllocation(
        val sectionId: String,
        val available: Int,
        val questions: List<Question>
    )

    data class CustomSectionsValidationResult(
        val isValid: Boolean,
        val totalAvailable: Int,
        val totalRequested: Int,
        val allocations: List<CustomSectionAllocation>,
        val issues: List<ValidationIssue>
    )

    fun getCandidateQuestionsForCustomSection(
        appId: String,
        section: CustomMockTestSection,
        allQuestions: List<Question>,
        monthlyCurrentAffairs: List<MonthlyCurrentAffairsModel> = emptyList(),
        attemptedQuestionIds: Set<String> = emptySet(),
        bookmarkedQuestionIds: Set<String> = emptySet()
    ): List<Question> {
        val selectedMonthIds = section.currentAffairsMonths
            .map { it.removePrefix("ca-month-") }
            .toSet()
        val matchingMonths = if (section.currentAffairsSelectedAll) {
            monthlyCurrentAffairs.filter { it.isActive && !it.isArchived }
        } else {
            monthlyCurrentAffairs.filter { it.id in selectedMonthIds }
        }
        val monthQuestions = matchingMonths.flatMap { month ->
            month.questions + month.sets.flatMap { it.questions }
        }
        val monthQuestionIds = monthQuestions.mapTo(mutableSetOf()) { it.id }
        val allCandidates = (allQuestions + monthQuestions).distinctBy { it.id }

        return allCandidates.filter { question ->
            val matchesApp = question.appId == appId || question.appId == "ALL" ||
                question.subjectId == "subj-current-affairs"
            val matchesSource = if (question.subjectId == "subj-current-affairs") {
                section.currentAffairsSelectedAll ||
                    question.id in monthQuestionIds ||
                    (matchingMonths.isNotEmpty() && matchingMonths.any { month ->
                        question.unitId == month.id ||
                            (question.id.contains(month.month.take(3), ignoreCase = true) &&
                                question.id.contains(month.year)) ||
                            (question.subtopic.contains(month.month, ignoreCase = true) &&
                                question.subtopic.contains(month.year))
                    })
            } else {
                val subjectIsWhole = question.subjectId in section.entireSubjectIds
                val matchesUnit = question.unitId in section.unitIds
                val matchesTopic = question.topicId in section.topicIds
                val parentAllowed = question.subjectId in section.subjectIds ||
                    subjectIsWhole ||
                    section.subjectIds.isEmpty()
                subjectIsWhole || (parentAllowed && (matchesUnit || matchesTopic))
            }
            val matchesLanguage = section.languageFilter.equals("All", true) ||
                question.language.equals(section.languageFilter, true)
            val matchesBookmark = !section.bookmarkedOnly || question.id in bookmarkedQuestionIds
            val matchesAttempt = when (section.attemptedFilter) {
                "Unattempted Only" -> question.id !in attemptedQuestionIds
                "Previously Attempted" -> question.id in attemptedQuestionIds
                else -> true
            }
            val matchesBatch = section.uploadBatchFilter.isBlank() ||
                question.importBatchId == section.uploadBatchFilter
            val matchesManual = section.manuallySelectedQuestionIds.isEmpty() ||
                question.id in section.manuallySelectedQuestionIds
            val matchesDifficulty = section.difficulty.isBlank() ||
                section.difficulty.equals("Mixed", true) ||
                question.difficulty.equals(section.difficulty, true)

            matchesApp && matchesSource && matchesLanguage && matchesBookmark &&
                matchesAttempt && matchesBatch && matchesManual && matchesDifficulty && question.isActive
        }
    }

    fun validateCustomSections(
        appId: String,
        sections: List<CustomMockTestSection>,
        allQuestions: List<Question>,
        monthlyCurrentAffairs: List<MonthlyCurrentAffairsModel> = emptyList(),
        excludedQuestionIds: Set<String> = emptySet()
    ): CustomSectionsValidationResult {
        if (sections.isEmpty()) {
            return CustomSectionsValidationResult(
                isValid = false,
                totalAvailable = 0,
                totalRequested = 0,
                allocations = emptyList(),
                issues = emptyList()
            )
        }

        val candidatesBySection = sections.map { section ->
            getCandidateQuestionsForCustomSection(
                appId = appId,
                section = section,
                allQuestions = allQuestions,
                monthlyCurrentAffairs = monthlyCurrentAffairs
            ).filterNot { it.id in excludedQuestionIds }.distinctBy { it.id }
        }
        val candidateIdsBySection = candidatesBySection.map { questions ->
            questions.mapTo(linkedSetOf()) { it.id }
        }
        val requestedCounts = sections.map { it.requestedQuestions.coerceAtLeast(0) }
        val slotSectionIndexes = requestedCounts.flatMapIndexed { index, count -> List(count) { index } }
        val questionOwnerById = mutableMapOf<String, Int>()
        val questionIdBySlot = mutableMapOf<Int, String>()

        fun assignSlot(slotIndex: Int, visitedQuestions: MutableSet<String>): Boolean {
            val sectionIndex = slotSectionIndexes[slotIndex]
            for (question in candidatesBySection[sectionIndex]) {
                if (!visitedQuestions.add(question.id)) continue
                val previousSlot = questionOwnerById[question.id]
                if (previousSlot == null || assignSlot(previousSlot, visitedQuestions)) {
                    questionOwnerById[question.id] = slotIndex
                    questionIdBySlot[slotIndex] = question.id
                    return true
                }
            }
            return false
        }

        slotSectionIndexes.indices.forEach { slotIndex ->
            assignSlot(slotIndex, mutableSetOf())
        }

        val questionById = candidatesBySection.flatten().associateBy { it.id }
        val allocations = sections.mapIndexed { index, section ->
            val usedByPreviousSections = questionIdBySlot
                .filterKeys { slot -> slotSectionIndexes[slot] < index }
                .values
                .toSet()
            val availableAfterPreviousSections = candidateIdsBySection[index].count {
                it !in usedByPreviousSections
            }
            val allocated = questionIdBySlot
                .filterKeys { slot -> slotSectionIndexes[slot] == index }
                .toSortedMap()
                .values
                .mapNotNull(questionById::get)
            CustomSectionAllocation(
                sectionId = section.id,
                available = availableAfterPreviousSections,
                questions = allocated
            )
        }

        val issues = mutableListOf<ValidationIssue>()
        sections.forEachIndexed { index, section ->
            val allocation = allocations[index]
            val hasSource = section.entireSubjectIds.isNotEmpty() ||
                section.unitIds.isNotEmpty() ||
                section.topicIds.isNotEmpty() ||
                section.currentAffairsSelectedAll ||
                section.currentAffairsMonths.any { monthId ->
                    monthlyCurrentAffairs.any { it.id == monthId.removePrefix("ca-month-") }
                }
            when {
                section.requestedQuestions <= 0 -> issues.add(
                    ValidationIssue(
                        sourceName = section.name,
                        requested = section.requestedQuestions,
                        available = allocation.available,
                        shortage = 0,
                        detailMessage = "Question count must be greater than zero.",
                        sectionId = section.id
                    )
                )
                !hasSource -> issues.add(
                    ValidationIssue(
                        sourceName = section.name,
                        requested = section.requestedQuestions,
                        available = allocation.available,
                        shortage = section.requestedQuestions,
                        detailMessage = "Select at least one valid question source.",
                        sectionId = section.id
                    )
                )
                allocation.available < section.requestedQuestions ||
                    allocation.questions.size < section.requestedQuestions -> issues.add(
                    ValidationIssue(
                        sourceName = section.name,
                        requested = section.requestedQuestions,
                        available = allocation.available,
                        shortage = (section.requestedQuestions - allocation.available).coerceAtLeast(0),
                        detailMessage = "Insufficient questions in ${section.name}. Required: ${section.requestedQuestions}, Available: ${allocation.available}. Please select additional Units/Topics or reduce the question count.",
                        sectionId = section.id
                    )
                )
            }
        }

        return CustomSectionsValidationResult(
            isValid = issues.isEmpty() &&
                allocations.indices.all { allocations[it].questions.size == requestedCounts[it] },
            totalAvailable = candidateIdsBySection.flatten().toSet().size,
            totalRequested = sections.sumOf { it.requestedQuestions.coerceAtLeast(0) },
            allocations = allocations,
            issues = issues
        )
    }

    fun getCandidateQuestionsForConfig(
        appId: String,
        config: SubjectQuestionConfig,
        allQuestions: List<Question>,
        difficulty: String = "Mixed"
    ): List<Question> {
        val matching = allQuestions.filter { question ->
            (question.appId == appId || question.subjectId == "subj-current-affairs" || question.appId == "ALL") &&
                question.subjectId == config.subjectId &&
                ((config.unitIds.isEmpty() && config.topicIds.isEmpty()) ||
                    (config.unitIds.isNotEmpty() && question.unitId in config.unitIds) ||
                    (config.topicIds.isNotEmpty() && question.topicId in config.topicIds)) &&
                (config.setNames.isEmpty() || question.setName in config.setNames) &&
                question.isActive
        }
        return if (difficulty.isBlank() || difficulty.equals("Mixed", ignoreCase = true)) {
            matching
        } else {
            matching.filter { it.difficulty.equals(difficulty, ignoreCase = true) }
        }
    }

    fun validateConfigs(
        appId: String,
        configs: List<SubjectQuestionConfig>,
        allQuestions: List<Question>,
        difficulty: String = "Mixed",
        selectionMode: String = "Balanced",
        targetTotalQuestions: Int = 0
    ): EngineValidationResult {
        if (configs.isEmpty()) return EngineValidationResult(isValid = false)

        val sorted = configs.sortedBy {
            when {
                it.topicIds.isNotEmpty() -> 0
                it.unitIds.isNotEmpty() -> 1
                else -> 2
            }
        }
        val reservedIds = mutableSetOf<String>()
        val issues = mutableListOf<ValidationIssue>()
        var availableTotal = 0
        sorted.forEach { config ->
            val candidates = getCandidateQuestionsForConfig(appId, config, allQuestions, difficulty)
            val available = candidates.count { it.id !in reservedIds }
            availableTotal += available
            if (selectionMode.equals("Manual", ignoreCase = true)) {
                if (config.requestedCount <= 0 || config.requestedCount > available) {
                    issues.add(
                        ValidationIssue(
                            sourceName = config.subjectName,
                            requested = config.requestedCount,
                            available = available,
                            shortage = (config.requestedCount - available).coerceAtLeast(0),
                            detailMessage = "Requested ${config.requestedCount}; only $available unique eligible questions are available."
                        )
                    )
                } else {
                    reservedIds.addAll(candidates.asSequence().map { it.id }.filter { it !in reservedIds }.take(config.requestedCount))
                }
            }
        }
        val requested = if (selectionMode.equals("Manual", ignoreCase = true)) {
            configs.sumOf { it.requestedCount }
        } else {
            targetTotalQuestions
        }
        if (requested > availableTotal) {
            issues.add(
                ValidationIssue(
                    sourceName = "Total pool",
                    requested = requested,
                    available = availableTotal,
                    shortage = requested - availableTotal,
                    detailMessage = "Requested $requested questions; only $availableTotal unique eligible questions are available."
                )
            )
        }
        return EngineValidationResult(
            isValid = issues.isEmpty() && requested > 0,
            totalAvailable = availableTotal,
            totalRequested = requested,
            issues = issues
        )
    }

    fun generateTest(
        appId: String,
        title: String,
        examType: String = "Custom",
        testMode: MockTestMode = MockTestMode.FULL_LENGTH,
        configs: List<SubjectQuestionConfig>,
        totalQuestions: Int = configs.sumOf { it.requestedCount }.coerceAtLeast(1),
        positiveMarks: Double = 1.0,
        negativeMarks: Double = 0.33,
        durationMinutes: Int = 90,
        totalMarks: Double = totalQuestions * positiveMarks,
        difficulty: String = "Mixed",
        selectionMode: String = "Balanced",
        selectedSubjectNames: List<String> = emptyList(),
        selectedUnitNames: List<String> = emptyList(),
        selectedTopicNames: List<String> = emptyList(),
        selectedCurrentAffairsMonths: List<String> = emptyList(),
        availableQuestionPoolCount: Int = 0,
        examMode: String = "REAL_EXAM",
        randomizeQuestionOrder: Boolean = true,
        randomizeAnswerOptions: Boolean = false,
        allQuestions: List<Question>,
        pastTests: List<GeneratedMockTest> = emptyList(),
        customSections: List<CustomMockTestSection> = emptyList(),
        monthlyCurrentAffairs: List<MonthlyCurrentAffairsModel> = emptyList(),
        excludePreviouslyUsedQuestions: Boolean = false,
        allowPreviouslyUsedQuestions: Boolean = false,
        paperVersion: Int = 1,
        configurationId: String = UUID.randomUUID().toString()
    ): GeneratedMockTest {
        require(durationMinutes > 0) { "Exam duration must be greater than zero." }

        val priorQuestionIds = if (excludePreviouslyUsedQuestions && !allowPreviouslyUsedQuestions) {
            pastTests.flatMap { it.questions }.map { it.id }.toSet()
        } else {
            emptySet()
        }

        if (customSections.isNotEmpty()) {
            val validation = validateCustomSections(
                appId = appId,
                sections = customSections,
                allQuestions = allQuestions.filter { it.id !in priorQuestionIds },
                monthlyCurrentAffairs = monthlyCurrentAffairs,
                excludedQuestionIds = priorQuestionIds
            )
            require(validation.isValid) {
                validation.issues.firstOrNull()?.detailMessage
                    ?: "Unable to allocate the requested number of unique questions to every custom section."
            }
            val questionsById = (allQuestions + monthlyCurrentAffairs.flatMap { month ->
                month.questions + month.sets.flatMap { it.questions }
            }).distinctBy { it.id }.associateBy { it.id }
            val orderedSections = customSections.mapIndexed { index, section ->
                section.copy(sectionOrder = index)
            }
            val sectionQuestionIds = linkedMapOf<String, List<String>>()
            val finalQuestions = mutableListOf<Question>()
            val finalSections = orderedSections.mapIndexed { index, section ->
                val allocated = validation.allocations[index].questions
                    .mapNotNull { questionsById[it.id] }
                    .let { sectionQuestions ->
                        if (randomizeQuestionOrder) sectionQuestions.shuffled() else sectionQuestions
                    }
                    .let { sectionQuestions ->
                        if (randomizeAnswerOptions) sectionQuestions.map { it.shuffledOptions() } else sectionQuestions
                    }
                require(allocated.size == section.requestedQuestions) {
                    "Unable to generate exactly ${section.requestedQuestions} questions for ${section.name}."
                }
                sectionQuestionIds[section.id] = allocated.map { it.id }
                finalQuestions.addAll(allocated)
                section.copy(allocatedQuestionIds = allocated.map { it.id })
            }
            val effectiveTotal = finalQuestions.size
            require(effectiveTotal == validation.totalRequested) {
                "Unable to generate exactly ${validation.totalRequested} questions for the configured custom sections."
            }
            return GeneratedMockTest(
                id = UUID.randomUUID().toString(),
                appId = appId,
                title = title.ifBlank { "${examType.trim()} Mock Test #${pastTests.size + 1}" },
                subjectConfigs = configs,
                totalQuestions = effectiveTotal,
                positiveMarks = positiveMarks,
                negativeMarks = negativeMarks,
                durationMinutes = durationMinutes,
                questions = finalQuestions,
                examType = examType,
                testMode = testMode,
                selectedSubjectNames = selectedSubjectNames,
                selectedUnitNames = selectedUnitNames,
                selectedTopicNames = selectedTopicNames,
                selectedCurrentAffairsMonths = selectedCurrentAffairsMonths,
                availableQuestionPoolCount = validation.totalAvailable,
                difficulty = difficulty,
                selectionMode = "Custom Sections",
                totalMarks = if (totalMarks > 0) totalMarks else effectiveTotal * positiveMarks,
                examMode = examMode,
                questionOrderRandomized = randomizeQuestionOrder,
                answerOptionRandomized = randomizeAnswerOptions,
                customSections = finalSections,
                sectionQuestionIds = sectionQuestionIds,
                paperVersion = paperVersion,
                configurationId = configurationId,
                allowPreviouslyUsedQuestions = allowPreviouslyUsedQuestions
            )
        }

        require(totalQuestions > 0) { "Question count must be greater than zero." }
        require(configs.isNotEmpty()) { "Select at least one question source." }

        val candidates = configs.flatMap { getCandidateQuestionsForConfig(appId, it, allQuestions, difficulty) }
            .distinctBy { it.id }
            .filter { it.id !in priorQuestionIds }
        require(candidates.size >= totalQuestions) {
            "Only ${candidates.size} eligible unique questions are available; $totalQuestions are required."
        }

        val effectiveConfigs = when {
            selectionMode.equals("Manual", ignoreCase = true) -> configs
            selectionMode.equals("Random", ignoreCase = true) -> configs
            else -> distributeBalancedCounts(configs, totalQuestions, appId, allQuestions, difficulty)
        }

        val selected = mutableListOf<Question>()
        val chosenIds = mutableSetOf<String>()
        if (selectionMode.equals("Random", ignoreCase = true)) {
            selected.addAll(candidates.shuffled().take(totalQuestions))
        } else {
            val orderedConfigs = effectiveConfigs.sortedBy {
                when {
                    it.topicIds.isNotEmpty() -> 0
                    it.unitIds.isNotEmpty() -> 1
                    else -> 2
                }
            }
            orderedConfigs.forEach { config ->
                val needed = config.requestedCount.coerceAtLeast(0)
                val eligible = getCandidateQuestionsForConfig(appId, config, allQuestions, difficulty)
                    .filter { it.id !in priorQuestionIds && it.id !in chosenIds }
                val newlySelected = eligible.shuffled().take(needed)
                selected.addAll(newlySelected)
                chosenIds.addAll(newlySelected.map { it.id })
            }
            if (selected.size < totalQuestions) {
                val remaining = candidates.filter { it.id !in chosenIds }.shuffled()
                selected.addAll(remaining.take(totalQuestions - selected.size))
            }
        }

        val uniqueSelection = selected.distinctBy { it.id }.take(totalQuestions)
        require(uniqueSelection.size == totalQuestions) {
            "Unable to generate exactly $totalQuestions unique eligible questions."
        }
        val questionOrder = if (randomizeQuestionOrder) uniqueSelection.shuffled() else uniqueSelection
        val finalQuestions = if (randomizeAnswerOptions) questionOrder.map { it.shuffledOptions() } else questionOrder
        var sectionQuestionOffset = 0
        val sectionQuestionIds = customSections.associate { section ->
            val allocated = finalQuestions
                .drop(sectionQuestionOffset)
                .take(section.requestedQuestions.coerceAtLeast(0))
                .map { it.id }
            sectionQuestionOffset += section.requestedQuestions.coerceAtLeast(0)
            section.id to allocated
        }

        return GeneratedMockTest(
            id = UUID.randomUUID().toString(),
            appId = appId,
            title = title.ifBlank { "${examType.trim()} Mock Test #${pastTests.size + 1}" },
            subjectConfigs = effectiveConfigs,
            totalQuestions = finalQuestions.size,
            positiveMarks = positiveMarks,
            negativeMarks = negativeMarks,
            durationMinutes = durationMinutes,
            questions = finalQuestions,
            examType = examType,
            testMode = testMode,
            selectedSubjectNames = selectedSubjectNames,
            selectedUnitNames = selectedUnitNames,
            selectedTopicNames = selectedTopicNames,
            selectedCurrentAffairsMonths = selectedCurrentAffairsMonths,
            availableQuestionPoolCount = if (availableQuestionPoolCount > 0) availableQuestionPoolCount else candidates.size,
            difficulty = difficulty,
            selectionMode = selectionMode,
            totalMarks = if (totalMarks > 0) totalMarks else finalQuestions.size * positiveMarks,
            examMode = examMode,
            questionOrderRandomized = randomizeQuestionOrder,
            answerOptionRandomized = randomizeAnswerOptions,
            customSections = customSections,
            sectionQuestionIds = sectionQuestionIds,
            paperVersion = paperVersion,
            configurationId = configurationId,
            allowPreviouslyUsedQuestions = allowPreviouslyUsedQuestions
        )
    }

    private fun distributeBalancedCounts(
        configs: List<SubjectQuestionConfig>,
        totalQuestions: Int,
        appId: String,
        allQuestions: List<Question>,
        difficulty: String
    ): List<SubjectQuestionConfig> {
        if (configs.isEmpty() || totalQuestions <= 0) return configs
        val capacities = configs.map {
            getCandidateQuestionsForConfig(appId, it, allQuestions, difficulty).distinctBy { q -> q.id }.size
        }
        val allocations = IntArray(configs.size)
        var remaining = totalQuestions
        while (remaining > 0) {
            var progressed = false
            for (index in configs.indices) {
                if (allocations[index] < capacities[index] && remaining > 0) {
                    allocations[index]++
                    remaining--
                    progressed = true
                }
            }
            if (!progressed) break
        }
        return configs.mapIndexed { index, config -> config.copy(requestedCount = allocations[index]) }
    }

    fun getCandidateQuestionsForSection(
        appId: String,
        section: CustomMockTestSection,
        allQuestions: List<Question>,
        subjects: List<Any> = emptyList(),
        attemptedQuestionIds: Set<String> = emptySet(),
        bookmarkedQuestionIds: Set<String> = emptySet()
    ): List<Question> {
        return allQuestions.filter { q ->
            val matchesApp = q.appId == appId || q.appId == "ALL" || q.subjectId == "subj-current-affairs"
            val matchesSubj = section.entireSubjectIds.isEmpty() || q.subjectId in section.entireSubjectIds || (q.subjectId in section.subjectIds)
            val matchesUnit = section.unitIds.isEmpty() || q.unitId in section.unitIds
            val matchesTopic = section.topicIds.isEmpty() || q.topicId in section.topicIds
            val matchesLang = section.languageFilter.equals("All", true) || q.language.equals(section.languageFilter, true)
            val matchesBookmark = !section.bookmarkedOnly || q.id in bookmarkedQuestionIds
            val matchesAttempt = when (section.attemptedFilter) {
                "Unattempted Only" -> q.id !in attemptedQuestionIds
                "Previously Attempted" -> q.id in attemptedQuestionIds
                else -> true
            }
            val matchesBatch = section.uploadBatchFilter.isBlank() || q.importBatchId == section.uploadBatchFilter
            
            matchesApp && matchesSubj && matchesUnit && matchesTopic && matchesLang && matchesBookmark && matchesAttempt && matchesBatch && q.isActive
        }
    }

    fun createEditedPaperVersion(
        basePaper: GeneratedMockTest,
        editedSections: List<CustomMockTestSection>,
        editedQuestions: List<Question>,
        editedSectionQuestionIds: Map<String, List<String>>,
        newTitle: String,
        asNewVersion: Boolean = false
    ): GeneratedMockTest {
        return basePaper.copy(
            title = newTitle,
            questions = editedQuestions,
            totalQuestions = editedQuestions.size,
            totalMarks = editedQuestions.size * basePaper.positiveMarks,
            customSections = editedSections,
            sectionQuestionIds = editedSectionQuestionIds,
            paperVersion = if (asNewVersion) basePaper.paperVersion + 1 else basePaper.paperVersion
        )
    }

    fun analyzePaperQuality(test: GeneratedMockTest): PaperQualityReport {
        val qIds = test.questions.map { it.id }
        val duplicates = qIds.groupBy { it }.filter { it.value.size > 1 }.keys.toList()
        val missingExplanations = test.questions.filter { it.explanation.isNullOrBlank() }.map { it.id }
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        if (test.questions.isEmpty()) errors.add("Test has zero questions.")
        if (duplicates.isNotEmpty()) errors.add("Found ${duplicates.size} duplicate questions.")
        if (test.durationMinutes <= 0) warnings.add("Duration is set to 0 or negative.")
        return PaperQualityReport(
            totalSections = test.customSections.size.coerceAtLeast(1),
            totalQuestions = test.questions.size,
            totalDurationMinutes = test.durationMinutes,
            maximumMarks = test.totalMarks,
            duplicateQuestionIds = duplicates,
            missingExplanationQuestionIds = missingExplanations,
            unmappedQuestionCount = 0,
            warnings = warnings,
            errors = errors
        )
    }

    fun builtInExamTemplates(appId: String, appName: String): List<ExamTemplate> {
        return listOf(
            ExamTemplate(
                templateName = "$appName Full-Length Standard",
                description = "Comprehensive standard mock test covering all subjects.",
                totalQuestions = 100,
                durationMinutes = 90,
                positiveMarks = 1.0,
                negativeMarks = 0.33,
                isBuiltIn = true
            ),
            ExamTemplate(
                templateName = "$appName Quick Practice",
                description = "Compact 50-question rapid revision test.",
                totalQuestions = 50,
                durationMinutes = 45,
                positiveMarks = 1.0,
                negativeMarks = 0.25,
                isBuiltIn = true
            )
        )
    }
}
