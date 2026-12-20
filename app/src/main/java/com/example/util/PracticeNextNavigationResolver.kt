package com.example.util

import com.example.data.SampleData
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.PracticeSetModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel

data class PracticeNextNavigationInput(
    val subjectId: String,
    val unitId: String,
    val topicId: String,
    val setName: String,
    val setId: String,
    val subtopicId: String = "",
    val subtopicTitle: String = "",
    val currentQuestions: List<Question> = emptyList()
)

data class ResolvedNextPracticeTarget(
    val hasNextItem: Boolean,
    val nextButtonTitle: String? = null,
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val setName: String = "",
    val setId: String = "",
    val subtopicId: String = "",
    val subtopicTitle: String = "",
    val questions: List<Question> = emptyList()
)

/**
 * Resolves "Next Set" and "Next Subtopic" progression from ResultScreen while preserving
 * full Exam / Subject / Unit / Topic / Set context and aligning 1:1 with TopicSetsScreen
 * and SetSubtopicsScreen set & subtopic generation rules.
 */
object PracticeNextNavigationResolver {

    fun resolveFromSampleData(
        input: PracticeNextNavigationInput,
        activeAppId: String = SampleData.currentActiveAppId.value
    ): ResolvedNextPracticeTarget {
        val normAppId = TenantAuthManager.normalizeInternalAppId(activeAppId).ifBlank { activeAppId }
        val appSubjects = SampleData.getSubjectsForApp(normAppId)
            .ifEmpty { SampleData.subjectsState.toList() }
        return resolve(
            input = input,
            activeAppId = normAppId,
            subjects = appSubjects,
            allQuestions = SampleData.questionsState.toList(),
            monthlyCurrentAffairs = SampleData.getMonthlyCurrentAffairs()
        )
    }

    fun resolve(
        input: PracticeNextNavigationInput,
        activeAppId: String,
        subjects: List<Subject>,
        allQuestions: List<Question>,
        monthlyCurrentAffairs: List<MonthlyCurrentAffairsModel> = emptyList(),
        fallbackSets: List<PracticeSetModel> = emptyList()
    ): ResolvedNextPracticeTarget {
        // 1. Current Affairs progression (within month sets -> next available month)
        if (input.subjectId == "subj-current-affairs" ||
            input.unitId.startsWith("ca-") ||
            input.topicId.startsWith("ca-")
        ) {
            return resolveCurrentAffairsNext(input, monthlyCurrentAffairs)
        }

        val normAppId = TenantAuthManager.normalizeInternalAppId(activeAppId).ifBlank { activeAppId }
        val resolvedHierarchy = resolveHierarchy(
            subjectId = input.subjectId,
            unitId = input.unitId,
            topicId = input.topicId,
            subjects = subjects
        )
        val subject = resolvedHierarchy.first
        val unit = resolvedHierarchy.second
        val topic = resolvedHierarchy.third

        val topicQuestions = resolveTopicQuestions(
            subjectId = input.subjectId,
            subjectAppId = subject?.appId.orEmpty().ifBlank { normAppId },
            unit = unit,
            topic = topic,
            topicId = input.topicId,
            activeAppId = normAppId,
            allQuestions = allQuestions
        )

        // 2. Subtopic progression (supports both SetSubtopicsScreen and TopicSetsScreen subtopics)
        if (input.subtopicTitle.isNotBlank() || input.subtopicId.isNotBlank()) {
            return resolveSubtopicNext(
                input = input,
                subjectId = subject?.id ?: input.subjectId,
                unitId = unit?.id ?: input.unitId,
                topic = topic,
                topicQuestions = topicQuestions
            )
        }

        // 3. Practice Set progression (Set 01 -> Set 02 -> ... -> All Completed)
        val practiceSetQuestions = if (topicQuestions.isNotEmpty()) {
            val nonSub = topicQuestions.filter { !it.contentLevel.equals("SUBTOPIC", ignoreCase = true) }
            nonSub.ifEmpty { topicQuestions }
        } else {
            resolveDirectLevelQuestions(
                subjectId = input.subjectId,
                unitId = input.unitId,
                topicId = input.topicId,
                activeAppId = normAppId,
                allQuestions = allQuestions
            )
        }

        val resolvedUnitId = unit?.id ?: input.unitId
        val resolvedTopicId = topic?.id ?: input.topicId
        val ownerId = "set-${input.subjectId}-$resolvedUnitId-$resolvedTopicId-all"
        val generatedSets = ContentStatisticsEngine.generatePracticeSetsForQuestions(
            ownerId = ownerId,
            questions = practiceSetQuestions
        ).ifEmpty { fallbackSets }

        if (generatedSets.isEmpty()) {
            return ResolvedNextPracticeTarget(hasNextItem = false)
        }

        val currentSetIdx = findCurrentSetIndex(generatedSets, input)
        if (currentSetIdx in 0 until generatedSets.lastIndex) {
            for (idx in (currentSetIdx + 1) until generatedSets.size) {
                val nextSet = generatedSets[idx]
                if (nextSet.questions.isNotEmpty()) {
                    return ResolvedNextPracticeTarget(
                        hasNextItem = true,
                        nextButtonTitle = "Next Set →",
                        subjectId = input.subjectId,
                        unitId = input.unitId,
                        topicId = input.topicId,
                        setName = nextSet.title,
                        setId = nextSet.id,
                        subtopicId = "",
                        subtopicTitle = "",
                        questions = nextSet.questions
                    )
                }
            }
        }

        return ResolvedNextPracticeTarget(hasNextItem = false)
    }

    private fun resolveCurrentAffairsNext(
        input: PracticeNextNavigationInput,
        monthlyList: List<MonthlyCurrentAffairsModel>
    ): ResolvedNextPracticeTarget {
        val currentMonth = monthlyList.find { m ->
            (input.unitId.isNotBlank() && m.id == input.unitId) ||
                (input.topicId.isNotBlank() && m.id == input.topicId)
        } ?: monthlyList.find { m ->
            m.sets.any { s ->
                (input.setId.isNotBlank() && s.id == input.setId) ||
                    (input.topicId.isNotBlank() && s.id == input.topicId)
            }
        } ?: monthlyList.find { m ->
            m.sets.any { s ->
                input.setName.isNotBlank() && s.title.equals(input.setName, ignoreCase = true)
            }
        } ?: monthlyList.firstOrNull()

        if (currentMonth != null) {
            val setIdx = currentMonth.sets.indexOfFirst {
                (input.setId.isNotBlank() && it.id == input.setId) ||
                    (input.topicId.isNotBlank() && it.id == input.topicId)
            }.takeIf { it != -1 } ?: currentMonth.sets.indexOfFirst {
                input.setName.isNotBlank() && it.title.equals(input.setName, ignoreCase = true)
            }
            if (setIdx != -1 && setIdx < currentMonth.sets.size - 1) {
                for (sIdx in (setIdx + 1) until currentMonth.sets.size) {
                    val nextSet = currentMonth.sets[sIdx]
                    if (nextSet.questions.isNotEmpty()) {
                        return ResolvedNextPracticeTarget(
                            hasNextItem = true,
                            nextButtonTitle = "Next →",
                            subjectId = "subj-current-affairs",
                            unitId = currentMonth.id,
                            topicId = nextSet.id,
                            setName = nextSet.title,
                            setId = nextSet.id,
                            questions = nextSet.questions
                        )
                    }
                }
            }

            val monthIdx = monthlyList.indexOf(currentMonth)
            if (monthIdx != -1 && monthIdx < monthlyList.size - 1) {
                for (mIdx in (monthIdx + 1) until monthlyList.size) {
                    val nextMonth = monthlyList[mIdx]
                    val nextSet = nextMonth.sets.firstOrNull()
                    val nextQs = nextSet?.questions?.ifEmpty { nextMonth.questions } ?: nextMonth.questions
                    val nextSetId = nextSet?.id ?: nextMonth.id
                    val nextSetName = nextSet?.title ?: "${nextMonth.month} ${nextMonth.year} Current Affairs"
                    if (nextQs.isNotEmpty()) {
                        return ResolvedNextPracticeTarget(
                            hasNextItem = true,
                            nextButtonTitle = "Next →",
                            subjectId = "subj-current-affairs",
                            unitId = nextMonth.id,
                            topicId = nextSetId,
                            setName = nextSetName,
                            setId = nextSetId,
                            questions = nextQs
                        )
                    }
                }
            }
        }

        return ResolvedNextPracticeTarget(hasNextItem = false)
    }

    private fun resolveSubtopicNext(
        input: PracticeNextNavigationInput,
        subjectId: String,
        unitId: String,
        topic: TopicModel?,
        topicQuestions: List<Question>
    ): ResolvedNextPracticeTarget {
        val topicId = topic?.id ?: input.topicId
        val ownerBaseId = "set-$subjectId-$unitId-$topicId-all"
        val setsList = ContentStatisticsEngine.generatePracticeSetsForQuestions(
            ownerId = ownerBaseId,
            questions = topicQuestions
        )

        val matchedSet = if (input.setId.isNotBlank() || input.subtopicId.startsWith("subtopic-")) {
            setsList.find { set ->
                (input.setId.isNotBlank() && set.id == input.setId) ||
                    input.subtopicId.startsWith("subtopic-${set.id}-")
            }
        } else {
            null
        }

        val resolvedSubtopics: List<Triple<String, String, List<Question>>> = if (matchedSet != null) {
            // Exact SetSubtopicsScreen subtopic ordering and question assignment
            val setQuestions = matchedSet.questions.ifEmpty { topicQuestions }
            val fromSetQuestions = setQuestions.map { it.subtopic.trim() }.filter { it.isNotBlank() }.distinct()
            val explicitTopicSubs = topic?.subtopics?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
            val combinedTitles = (fromSetQuestions + explicitTopicSubs).distinctBy { it.lowercase() }.ifEmpty {
                if (setQuestions.isNotEmpty() && topic != null) {
                    listOf("${topic.name} – Core Concepts")
                } else {
                    emptyList()
                }
            }
            val setQuestionsBySub = setQuestions.groupBy { it.subtopic.trim().lowercase() }
            val topicQuestionsBySub = topicQuestions.groupBy { it.subtopic.trim().lowercase() }
            combinedTitles.mapIndexed { index, subTitle ->
                val subLower = subTitle.lowercase()
                val matchedInSet = setQuestionsBySub[subLower].orEmpty()
                val matchedInTopic = topicQuestionsBySub[subLower].orEmpty()
                val assigned = when {
                    matchedInSet.isNotEmpty() -> matchedInSet
                    matchedInTopic.isNotEmpty() -> matchedInTopic
                    setQuestions.isNotEmpty() -> {
                        if (combinedTitles.size <= 1) {
                            setQuestions
                        } else {
                            val chunkSize = (setQuestions.size / combinedTitles.size).coerceAtLeast(1)
                            val startIdx = (index * chunkSize).coerceAtMost(setQuestions.lastIndex)
                            val endIdx = if (index == combinedTitles.lastIndex) {
                                setQuestions.size
                            } else {
                                ((index + 1) * chunkSize).coerceAtMost(setQuestions.size)
                            }
                            setQuestions.subList(startIdx, endIdx.coerceAtLeast(startIdx + 1))
                        }
                    }
                    else -> emptyList()
                }
                val subId = "subtopic-${matchedSet.id}-${index + 1}-${subTitle.hashCode()}"
                Triple(subId, subTitle, assigned)
            }
        } else {
            // Exact TopicSetsScreen subtopic ordering and question assignment
            val explicit = topic?.subtopics?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
            val fromQuestions = topicQuestions.map { it.subtopic.trim() }.filter { it.isNotBlank() }.distinct()
            val titles = when {
                fromQuestions.isNotEmpty() -> {
                    val matchedExplicit = explicit.filter { exp ->
                        fromQuestions.any { qSub -> qSub.equals(exp, ignoreCase = true) }
                    }
                    val additionalFromQuestions = fromQuestions.filter { qSub ->
                        matchedExplicit.none { exp -> exp.equals(qSub, ignoreCase = true) }
                    }
                    (matchedExplicit + additionalFromQuestions).distinctBy { it.lowercase() }
                }
                explicit.isNotEmpty() -> explicit.distinctBy { it.lowercase() }
                else -> emptyList()
            }
            val questionsBySub = topicQuestions.groupBy { it.subtopic.trim().lowercase() }
            titles.mapIndexed { index, subTitle ->
                val subId = "topic-sub-$topicId-${index + 1}-${subTitle.hashCode()}"
                val assigned = questionsBySub[subTitle.lowercase()].orEmpty()
                Triple(subId, subTitle, assigned)
            }
        }

        if (resolvedSubtopics.isEmpty()) {
            return ResolvedNextPracticeTarget(hasNextItem = false)
        }

        val normalizedSubIdTitle = input.subtopicId.removePrefix("subtopic-").trim()
        val currentIdx = resolvedSubtopics.indexOfFirst { (subId, subTitle, _) ->
            (input.subtopicId.isNotBlank() && subId == input.subtopicId) ||
                (input.subtopicTitle.isNotBlank() && subTitle.equals(input.subtopicTitle.trim(), ignoreCase = true)) ||
                (normalizedSubIdTitle.isNotBlank() && subTitle.equals(normalizedSubIdTitle, ignoreCase = true)) ||
                (input.setName.isNotBlank() && subTitle.equals(input.setName.trim(), ignoreCase = true))
        }

        if (currentIdx in 0 until resolvedSubtopics.lastIndex) {
            for (idx in (currentIdx + 1) until resolvedSubtopics.size) {
                val (nextSubId, nextSubTitle, nextQs) = resolvedSubtopics[idx]
                if (nextQs.isNotEmpty()) {
                    return ResolvedNextPracticeTarget(
                        hasNextItem = true,
                        nextButtonTitle = "Next Subtopic →",
                        subjectId = input.subjectId,
                        unitId = input.unitId,
                        topicId = input.topicId,
                        setName = nextSubTitle,
                        setId = matchedSet?.id ?: input.setId,
                        subtopicId = nextSubId,
                        subtopicTitle = nextSubTitle,
                        questions = nextQs
                    )
                }
            }
        }

        return ResolvedNextPracticeTarget(hasNextItem = false)
    }

    private fun resolveHierarchy(
        subjectId: String,
        unitId: String,
        topicId: String,
        subjects: List<Subject>
    ): Triple<Subject?, UnitModel?, TopicModel?> {
        val subj = subjects.find { it.id == subjectId }
            ?: subjects.find { s ->
                s.units.any { u ->
                    u.id == unitId || u.topics.any { t -> t.id == topicId }
                }
            }
        val unit = subj?.units?.find { it.id == unitId }
            ?: subj?.units?.find { u -> u.topics.any { t -> t.id == topicId } }
        val topic = unit?.topics?.find { it.id == topicId }
            ?: subj?.units?.flatMap { it.topics }?.find { it.id == topicId }
        return Triple(subj, unit, topic)
    }

    private fun resolveTopicQuestions(
        subjectId: String,
        subjectAppId: String,
        unit: UnitModel?,
        topic: TopicModel?,
        topicId: String,
        activeAppId: String,
        allQuestions: List<Question>
    ): List<Question> {
        val normActive = TenantAuthManager.normalizeInternalAppId(activeAppId).ifBlank { activeAppId }
        val normSubjApp = TenantAuthManager.normalizeInternalAppId(subjectAppId).ifBlank { normActive }

        fun matchesApp(qAppId: String): Boolean {
            if (qAppId.isBlank() || qAppId.equals("ALL", ignoreCase = true)) return true
            val normQ = TenantAuthManager.normalizeInternalAppId(qAppId).ifBlank { qAppId }
            return qAppId.equals(activeAppId, ignoreCase = true) ||
                normQ.equals(normActive, ignoreCase = true) ||
                normQ.equals(normSubjApp, ignoreCase = true)
        }

        val targetTopicId = topic?.id?.ifBlank { topicId } ?: topicId
        if (targetTopicId.isNotBlank()) {
            val direct = allQuestions.filter { q ->
                q.isActive &&
                    matchesApp(q.appId) &&
                    q.subjectId.equals(subjectId, ignoreCase = true) &&
                    (unit == null || q.unitId.isBlank() || q.unitId.equals(unit.id, ignoreCase = true)) &&
                    (q.topicId.equals(targetTopicId, ignoreCase = true) ||
                        (topic != null && q.topicId.equals(topic.name, ignoreCase = true)))
            }
            if (direct.isNotEmpty()) return direct

            val explicitSubs = topic?.subtopics
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty()
            if (explicitSubs.isNotEmpty()) {
                val bySubtopic = allQuestions.filter { q ->
                    q.isActive &&
                        matchesApp(q.appId) &&
                        q.subjectId.equals(subjectId, ignoreCase = true) &&
                        (unit == null || q.unitId.equals(unit.id, ignoreCase = true)) &&
                        q.subtopic.trim().lowercase() in explicitSubs
                }
                if (bySubtopic.isNotEmpty()) return bySubtopic
            }
        }

        return emptyList()
    }

    private fun resolveDirectLevelQuestions(
        subjectId: String,
        unitId: String,
        topicId: String,
        activeAppId: String,
        allQuestions: List<Question>
    ): List<Question> {
        val normActive = TenantAuthManager.normalizeInternalAppId(activeAppId).ifBlank { activeAppId }
        fun matchesApp(qAppId: String): Boolean {
            if (qAppId.isBlank() || qAppId.equals("ALL", ignoreCase = true)) return true
            return TenantAuthManager.normalizeInternalAppId(qAppId).equals(normActive, ignoreCase = true)
        }
        return allQuestions.filter { q ->
            q.isActive &&
                matchesApp(q.appId) &&
                q.subjectId.equals(subjectId, ignoreCase = true) &&
                (unitId.isBlank() || q.unitId.equals(unitId, ignoreCase = true)) &&
                (topicId.isBlank() || q.topicId.equals(topicId, ignoreCase = true))
        }
    }

    private fun findCurrentSetIndex(
        sets: List<PracticeSetModel>,
        input: PracticeNextNavigationInput
    ): Int {
        if (input.setId.isNotBlank()) {
            val byId = sets.indexOfFirst { it.id == input.setId }
            if (byId != -1) return byId
        }
        val cleanName = input.setName.trim()
        if (cleanName.isNotBlank()) {
            val byTitle = sets.indexOfFirst { it.title.trim().equals(cleanName, ignoreCase = true) }
            if (byTitle != -1) return byTitle

            val requestedNum = Regex("""\d+""").find(cleanName)?.value?.toIntOrNull()
            if (requestedNum != null) {
                val byNumber = sets.indexOfFirst { it.setNumber == requestedNum }
                if (byNumber != -1) return byNumber
            }
        }
        if (input.setId.isNotBlank()) {
            val idNum = Regex("""_set_(\d+)$|-(\d+)$""").find(input.setId)
                ?.let { m -> (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull() }
            if (idNum != null) {
                val byIdNum = sets.indexOfFirst { it.setNumber == idNum }
                if (byIdNum != -1) return byIdNum
            }
        }
        if (input.currentQuestions.isNotEmpty()) {
            val firstId = input.currentQuestions.first().id
            val byFirstQ = sets.indexOfFirst { s -> s.questions.any { it.id == firstId } }
            if (byFirstQ != -1) return byFirstQ
        }
        return -1
    }
}
