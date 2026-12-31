package com.example.util

import com.example.model.Question
import com.example.model.HighlightRange
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

sealed class SyllabusParseResult {
    data class Subjects(val subjects: List<Subject>) : SyllabusParseResult()
    data class Units(val units: List<UnitModel>) : SyllabusParseResult()
    data class Topics(val topics: List<TopicModel>) : SyllabusParseResult()
    data class HierarchyMcqs(val packages: List<HierarchyMcqPackage>) : SyllabusParseResult()
    data class FlatMcqs(val questions: List<Question>) : SyllabusParseResult()
    data class Error(val message: String) : SyllabusParseResult()
}

data class HierarchyMcqPackage(
    val subjectName: String,
    val unitName: String,
    val unitNumber: Int = 1,
    val topicName: String,
    val language: String = "Telugu",
    val subtopicPackages: List<SubtopicMcqPackage>
)

data class SubtopicMcqPackage(
    val subtopicName: String,
    val questions: List<Question>
)

data class McqValidationResult(
    val isValid: Boolean,
    val totalMcqs: Int = 0,
    val totalSubtopics: Int = 0,
    val hierarchyInfo: String = "",
    val errorMessage: String? = null
)

object SyllabusJsonParser {

    // Core hierarchy and question keys that must ALWAYS be preserved
    private val CORE_MCQ_KEYS = setOf(
        "topic", "topic_name", "topicid", "topic_id", "subject_topic", "title",
        "subtopics", "subtopic", "subtopic_name", "subtopicname",
        "subtopictitle", "subtopic_title", "subtopicid", "subtopic_id", "sub_topic",
        "section", "set_name", "setname", "subtopic_groups", "heading",
        "mcqs", "questions", "items", "question_bank",
        "question", "questiontext", "question_text", "q", "prompt", "stem", "text",
        "options", "optiona", "optionb", "optionc", "optiond", "choices", "answers", "label",
        "a", "b", "c", "d", "e", "f", 
        "answer", "right_answer", "rightanswer", "correct_answer", "correctanswer",
        "correctoption", "correct_option", "correct", "key", "correct_answer_text",
        "right_answer_index", "answerindex", "correct_option_index", "correctoptionindex",
        "shuffle_info", "shuffleinfo",
        "id", "mcq_id", "q_id", "question_id", "qid", "questionid", "code", "uid", "number",
        "explanation", "explanationtext", "solution", "desc", "difficulty", "language",
        "category", "categories", "tags", "source", "year", "exam",
        "marks", "negative_marks", "negativemarks", "question_type", "questiontype",
        "subject", "subject_name", "subjectid", "subject_id",
        "unit", "unit_name", "unitid", "unit_id", "unit_number", "unitnumber",
        "appid", "app_id", "content_level", "contentlevel",
        "subjects", "units", "topics"
    )

    fun extractSubtopicName(obj: JSONObject): String {
        val keys = listOf(
            "subtopic", "subtopicName", "subtopic_name", "subtopicTitle", "subtopic_title",
            "subtopicId", "subtopic_id", "sub_topic", "subTopic", "section", "setName", "set_name",
            "name", "heading"
        )
        for (k in keys) {
            val v = obj.optString(k, "").trim()
            if (v.isNotBlank()) return v
        }
        return ""
    }

    private fun extractRawAnswer(obj: JSONObject): String {
        val keys = listOf(
            "answer",
            "right_answer",
            "rightAnswer",
            "correct_answer",
            "correctAnswer",
            "correctOption",
            "correct_option",
            "correct",
            "key",
            "correct_answer_text"
        )
        for (k in keys) {
            val v = obj.optString(k, "").trim()
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    // Normalized metadata keys to recursively ignore anywhere in the JSON
    private val IGNORED_METADATA_KEYS = setOf(
        "coverage_method", "rules", "unique mcqs", "a-d options", "full-text answers",
        "no answer_option field", "no assertion & reason", "no assertion and reason",
        "no explanations", "descriptions", "generation instructions",
        "generation_instructions", "ai instructions", "ai_instructions", "metadata",
        "validation instructions", "validation_instructions", "comments", "comment",
        "total_mcqs", "notes", "system_instructions", "instructions",
        "guidelines", "meta", "summary", "coverage", "unique_mcqs", "a_d_options",
        "full_text_answers", "no_answer_option_field", "no_assertion_reason",
        "no_assertion_and_reason", "no_explanations", "system_rules", "admin_rules"
    )

    private fun isMetadataKey(key: String): Boolean {
        val cleanKey = key.trim().lowercase()
        val norm = cleanKey.replace("_", " ").replace("-", " ")
        if (CORE_MCQ_KEYS.contains(cleanKey) || CORE_MCQ_KEYS.contains(norm.replace(" ", ""))) {
            return false
        }
        if (IGNORED_METADATA_KEYS.contains(norm) || IGNORED_METADATA_KEYS.contains(cleanKey)) {
            return true
        }
        if (norm.startsWith("instruction") || norm.endsWith("instruction") || norm.contains("instructions")) return true
        if (norm.startsWith("rule") || norm.endsWith("rule") || norm.contains("rules")) return true
        if (norm.contains("coverage") || norm.contains("metadata")) return true
        if (norm.contains("ai rule") || norm.contains("system rule") || norm.contains("guideline")) return true
        return false
    }

    /**
     * SHA-256 Hashing Utility
     */
    fun calculateHash(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(input.toByteArray(StandardCharsets.UTF_8))
            hashBytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            "error-hashing"
        }
    }

    /**
     * Calculates a unique hash for a question based on its text and options.
     */
    fun calculateQuestionHash(questionText: String, options: Map<String, String>): String {
        val normalizedOptions = options.toSortedMap().values.joinToString("|") { 
            it.trim().lowercase().replace(Regex("\\s+"), " ")
        }
        val normalizedText = questionText.trim().lowercase().replace(Regex("\\s+"), " ")
        return calculateHash("$normalizedText||$normalizedOptions")
    }

    /**
     * Removes irrelevant metadata and instruction fields from JSON before processing or validation.
     */
    fun removeMetadata(jsonString: String): String {
        return try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                cleanJsonObject(obj)
                obj.toString()
            } else if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                cleanJsonArray(arr)
                arr.toString()
            } else {
                jsonString
            }
        } catch (e: Exception) {
            jsonString
        }
    }

    private fun cleanJsonObject(obj: JSONObject) {
        val keysToRemove = mutableListOf<String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (isMetadataKey(k)) {
                keysToRemove.add(k)
            } else {
                val v = obj.get(k)
                if (v is JSONObject) {
                    cleanJsonObject(v)
                } else if (v is JSONArray) {
                    cleanJsonArray(v)
                }
            }
        }
        keysToRemove.forEach { obj.remove(it) }
    }

    private fun cleanJsonArray(arr: JSONArray) {
        for (i in 0 until arr.length()) {
            val v = arr.get(i)
            if (v is JSONObject) {
                cleanJsonObject(v)
            } else if (v is JSONArray) {
                cleanJsonArray(v)
            }
        }
    }

    /**
     * Validates an uploaded JSON string strictly before importing.
     * Enforces:
     * - Topic exists
     * - Subtopics exists and non-empty
     * - Questions exist
     * - Options A-D exist
     * - Correct Answer exists and matches options
     * If an MCQ is invalid, returns a clear error message identifying the record without crashing.
     */
    private fun normalizeOptionText(raw: String): String =
        raw.trim().replace(Regex("""\s+"""), " ").trimEnd('.', ';', ',')

    private fun extractOptionIndexField(obj: JSONObject): Pair<String, Any?>? {
        val keys = listOf("correct_option_index", "correctOptionIndex", "right_answer_index", "answerIndex")
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                return k to obj.get(k)
            }
        }
        return null
    }

    private fun parseStrictIntIndex(raw: Any?): Int? {
        return when (raw) {
            is Int -> raw
            is Long -> if (raw in Int.MIN_VALUE..Int.MAX_VALUE) raw.toInt() else null
            is Number -> {
                val d = raw.toDouble()
                if (d.isFinite() && d == kotlin.math.floor(d) && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE) d.toInt() else null
            }
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }

    private fun declaredShuffleIndexBase(shuffleInfo: JSONObject?): Int? {
        val raw = shuffleInfo?.optString("indexing", "")?.trim()?.lowercase().orEmpty()
        return when {
            raw.startsWith("0") || raw.contains("zero") -> 0
            raw.startsWith("1") || raw.contains("one") -> 1
            else -> null
        }
    }

    /**
     * Detects whether a question array uses 0-based or 1-based option indices.
     * Prefers unambiguous evidence from actual indices + `correct_answer` cross-matching over
     * the optional `shuffle_info.indexing` metadata hint.
     */
    private fun detectOptionIndexBase(arr: JSONArray?, shuffleInfo: JSONObject?): Int? {
        if (arr == null || arr.length() == 0) return declaredShuffleIndexBase(shuffleInfo)
        var sawZero = false
        var sawLengthIndex = false
        var zeroTextMatches = 0
        var oneTextMatches = 0
        for (i in 0 until arr.length()) {
            val qObj = arr.optJSONObject(i) ?: continue
            val idxPair = extractOptionIndexField(qObj) ?: continue
            val idx = parseStrictIntIndex(idxPair.second) ?: continue
            val opts = extractOptionsMap(qObj).values.toList()
            if (opts.isEmpty()) continue
            if (idx == 0) sawZero = true
            if (idx == opts.size) sawLengthIndex = true
            val rawAns = extractRawAnswer(qObj)
            if (rawAns.isNotEmpty() && rawAns.toIntOrNull() == null) {
                val normAns = normalizeOptionText(rawAns)
                val matchZero = opts.indexOfFirst { normalizeOptionText(it).equals(normAns, ignoreCase = true) }
                if (matchZero >= 0) {
                    if (idx == matchZero) zeroTextMatches++
                    if (idx - 1 == matchZero) oneTextMatches++
                }
            }
        }
        if (oneTextMatches > zeroTextMatches && oneTextMatches > 0) return 1
        if (zeroTextMatches > oneTextMatches && zeroTextMatches > 0) return 0
        if (sawZero && !sawLengthIndex) return 0
        if (sawLengthIndex && !sawZero) return 1
        return declaredShuffleIndexBase(shuffleInfo)
    }

    private fun extractOptionKeyAtZeroBasedIndex(optionsMap: LinkedHashMap<String, String>, zeroBasedIndex: Int): String? {
        val keys = optionsMap.keys.toList()
        return keys.getOrNull(zeroBasedIndex)
    }

    private fun resolveValidatedOptionKey(
        obj: JSONObject,
        optionsMap: LinkedHashMap<String, String>,
        indexBaseHint: Int?
    ): Pair<String?, String?> {
        val rawAnswer = extractRawAnswer(obj)
        val idxPair = extractOptionIndexField(obj)
        val optsList = optionsMap.values.toList()
        val keysList = optionsMap.keys.toList()

        if (idxPair != null) {
            val rawIdxVal = parseStrictIntIndex(idxPair.second)
                ?: return null to "Invalid non-integer '${idxPair.first}' value '${idxPair.second}'."

            // If we also have a text answer, cross-validate 0-based or 1-based match strictly
            if (rawAnswer.isNotEmpty()) {
                val upper = rawAnswer.uppercase()
                if (optionsMap.containsKey(upper)) {
                    val matchedZero = keysList.indexOf(upper)
                    val ok = rawIdxVal == matchedZero || rawIdxVal - 1 == matchedZero
                    if (!ok) {
                        return null to "'${idxPair.first}' ($rawIdxVal) conflicts with answer '$rawAnswer' (option index ${matchedZero} / ${matchedZero + 1})."
                    }
                    return upper to null
                }
                val normRaw = normalizeOptionText(rawAnswer)
                val matchedZero = optsList.indexOfFirst { normalizeOptionText(it).equals(normRaw, ignoreCase = true) }
                if (matchedZero >= 0) {
                    val matchesZeroBased = rawIdxVal == matchedZero
                    val matchesOneBased = rawIdxVal - 1 == matchedZero
                    if (!matchesZeroBased && !matchesOneBased) {
                        return null to "'${idxPair.first}' ($rawIdxVal) does not match correct_answer '$rawAnswer' (found at 0-based index $matchedZero / 1-based index ${matchedZero + 1})."
                    }
                    return keysList[matchedZero] to null
                }
                // Fallback: letter-prefixed answer like "(A)" or "Option B"
                val letterMatch = Regex("""(?i)^(?:option|opt)?\s*[\(\[]?([A-F])[\)\]\.]?$""").find(rawAnswer)
                val extractedLetter = letterMatch?.groupValues?.getOrNull(1)?.uppercase()
                if (extractedLetter != null && optionsMap.containsKey(extractedLetter)) {
                    val matchedZero = keysList.indexOf(extractedLetter)
                    if (rawIdxVal != matchedZero && rawIdxVal - 1 != matchedZero) {
                        return null to "'${idxPair.first}' ($rawIdxVal) conflicts with answer '$rawAnswer'."
                    }
                    return extractedLetter to null
                }
                // If rawAnswer is non-empty text that doesn't match any option, report exact mismatch
                return null to "Correct answer '$rawAnswer' does not match any of options ${keysList.joinToString(", ")}."
            }

            // Only index provided (no text answer): resolve using indexBaseHint (default 0 if ambiguous in 0..size-1)
            val resolvedZero = when (indexBaseHint) {
                1 -> rawIdxVal - 1
                0 -> rawIdxVal
                else -> when {
                    rawIdxVal == 0 -> 0
                    rawIdxVal == optsList.size -> rawIdxVal - 1
                    rawIdxVal in 0 until optsList.size -> rawIdxVal
                    else -> -1
                }
            }
            val key = extractOptionKeyAtZeroBasedIndex(optionsMap, resolvedZero)
                ?: return null to "'${idxPair.first}' ($rawIdxVal) is out of range for ${optsList.size} options."
            return key to null
        }

        if (rawAnswer.isEmpty()) {
            return null to "Missing 'answer' or 'correct_option_index' field."
        }
        return null to null
    }

    fun validateJson(jsonString: String): McqValidationResult {
        val trimmed = jsonString.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) {
            return McqValidationResult(isValid = false, errorMessage = "JSON content is empty.")
        }

        try {
            val cleanedJson = removeMetadata(trimmed)
            if (cleanedJson.startsWith("{")) {
                val obj = JSONObject(cleanedJson)
                if (isHierarchyPackageObject(obj)) {
                    return validateSingleHierarchyPackage(obj)
                }
                if (obj.has("mcqs") || obj.has("questions") || obj.has("items")) {
                    val flatArr = obj.optJSONArray("mcqs")
                        ?: obj.optJSONArray("questions")
                        ?: obj.optJSONArray("items")
                    if (flatArr == null || flatArr.length() == 0) {
                        return McqValidationResult(isValid = false, errorMessage = "MCQ list is empty or not a JSON array.")
                    }
                    val shuffleInfo = obj.optJSONObject("shuffle_info") ?: obj.optJSONObject("shuffleInfo")
                    val indexBaseHint = detectOptionIndexBase(flatArr, shuffleInfo)
                    for (i in 0 until flatArr.length()) {
                        val item = flatArr.opt(i) as? JSONObject
                            ?: return McqValidationResult(isValid = false, errorMessage = "MCQ #${i + 1} is not a valid JSON object.")
                        val err = validateSingleMcqObj(item, i + 1, indexBaseHint = indexBaseHint)
                        if (err != null) return McqValidationResult(isValid = false, errorMessage = err)
                    }
                    return McqValidationResult(
                        isValid = true,
                        totalMcqs = flatArr.length(),
                        hierarchyInfo = "Flat MCQ List (${flatArr.length()} MCQs)"
                    )
                }
                if (obj.has("subjects")) {
                    return McqValidationResult(isValid = true, hierarchyInfo = "Full Syllabus Tree with Subjects")
                }
                if (obj.has("units")) {
                    return McqValidationResult(isValid = true, hierarchyInfo = "Units Syllabus Structure")
                }
                if (obj.has("topics")) {
                    return McqValidationResult(isValid = true, hierarchyInfo = "Topics Syllabus Structure")
                }
                // Check if it's a single MCQ object
                if (obj.has("question") || obj.has("questionText")) {
                    val err = validateSingleMcqObj(obj, 1)
                    return if (err == null) {
                        McqValidationResult(isValid = true, totalMcqs = 1, hierarchyInfo = "Single MCQ Item")
                    } else {
                        McqValidationResult(isValid = false, errorMessage = err)
                    }
                }
                return McqValidationResult(isValid = false, errorMessage = "Unrecognized JSON object structure. Expected 'mcqs', 'questions', 'topic', 'subtopics', or 'subjects'.")
            } else if (cleanedJson.startsWith("[")) {
                val array = JSONArray(cleanedJson)
                if (array.length() == 0) {
                    return McqValidationResult(isValid = false, errorMessage = "JSON array is empty.")
                }
                val first = array.getJSONObject(0)
                if (isHierarchyPackageObject(first)) {
                    var totalQ = 0
                    var totalS = 0
                    for (i in 0 until array.length()) {
                        val vRes = validateSingleHierarchyPackage(array.getJSONObject(i))
                        if (!vRes.isValid) return vRes
                        totalQ += vRes.totalMcqs
                        totalS += vRes.totalSubtopics
                    }
                    return McqValidationResult(
                        isValid = true,
                        totalMcqs = totalQ,
                        totalSubtopics = totalS,
                        hierarchyInfo = "Multiple Topics Hierarchy ($totalS subtopics, $totalQ MCQs)"
                    )
                } else if (first.has("question") || first.has("questionText")) {
                    for (i in 0 until array.length()) {
                        val qObj = array.getJSONObject(i)
                        val err = validateSingleMcqObj(qObj, i + 1)
                        if (err != null) return McqValidationResult(isValid = false, errorMessage = err)
                    }
                    return McqValidationResult(isValid = true, totalMcqs = array.length(), hierarchyInfo = "Flat MCQ List (${array.length()} MCQs)")
                }
                return McqValidationResult(isValid = true, hierarchyInfo = "JSON Array structure")
            }
            return McqValidationResult(isValid = false, errorMessage = "Invalid JSON syntax. Must start with '{' or '['.")
        } catch (e: Exception) {
            return McqValidationResult(isValid = false, errorMessage = "JSON Syntax Error: ${e.message}")
        }
    }

    private fun extractQuestionText(obj: JSONObject): String {
        return obj.optString(
            "question",
            obj.optString("questionText", obj.optString("question_text", obj.optString("q", obj.optString("prompt", obj.optString("stem", obj.optString("text", ""))))))
        ).trim()
    }

    private fun extractQuestionId(obj: JSONObject): String {
        return obj.optString("id", obj.optString("mcq_id", obj.optString("q_id", obj.optString("question_id", obj.optString("qid", obj.optString("questionId", obj.optString("code", obj.optString("uid", obj.optString("number", ""))))))))).trim()
    }

    private fun extractOptionsMap(obj: JSONObject): LinkedHashMap<String, String> {
        val optionsMap = linkedMapOf<String, String>()
        if (obj.has("options")) {
            val optVal = obj.get("options")
            if (optVal is JSONObject) {
                listOf("A", "B", "C", "D").forEach { k ->
                    val v = optVal.optString(k, optVal.optString(k.lowercase(), "")).trim()
                    if (v.isNotEmpty()) optionsMap[k] = v
                }
                val keys = optVal.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val normK = k.uppercase().trim()
                    if (!optionsMap.containsKey(normK)) {
                        optionsMap[normK] = optVal.optString(k, "").trim()
                    }
                }
            } else if (optVal is JSONArray) {
                val labels = listOf("A", "B", "C", "D", "E", "F")
                for (k in 0 until optVal.length()) {
                    val label = if (k < labels.size) labels[k] else ('A'.code + k).toChar().toString()
                    val elem = optVal.opt(k)
                    if (elem is JSONObject) {
                        val lbl = elem.optString("label", elem.optString("key", label)).trim().uppercase()
                        val txt = elem.optString("text", elem.optString("value", "")).trim()
                        if (txt.isNotBlank()) optionsMap[lbl.ifBlank { label }] = txt
                    } else if (elem != null) {
                        optionsMap[label] = elem.toString().trim()
                    }
                }
            }
        } else if (obj.has("choices")) {
            val choicesVal = obj.get("choices")
            if (choicesVal is JSONArray) {
                val labels = listOf("A", "B", "C", "D", "E", "F")
                for (k in 0 until choicesVal.length()) {
                    val label = if (k < labels.size) labels[k] else ('A'.code + k).toChar().toString()
                    val elem = choicesVal.opt(k)
                    if (elem is JSONObject) {
                        val lbl = elem.optString("label", elem.optString("key", label)).trim().uppercase()
                        val txt = elem.optString("text", elem.optString("value", "")).trim()
                        if (txt.isNotBlank()) optionsMap[lbl.ifBlank { label }] = txt
                    } else if (elem != null) {
                        optionsMap[label] = elem.toString().trim()
                    }
                }
            } else if (choicesVal is JSONObject) {
                listOf("A", "B", "C", "D").forEach { k ->
                    val v = choicesVal.optString(k, choicesVal.optString(k.lowercase(), "")).trim()
                    if (v.isNotEmpty()) optionsMap[k] = v
                }
                val keys = choicesVal.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val normK = k.uppercase().trim()
                    if (!optionsMap.containsKey(normK)) {
                        optionsMap[normK] = choicesVal.optString(k, "").trim()
                    }
                }
            }
        } else if (obj.has("answers")) {
            val ansObj = obj.optJSONObject("answers")
            if (ansObj != null) {
                listOf("A", "B", "C", "D").forEach { k ->
                    val v = ansObj.optString(k, ansObj.optString(k.lowercase(), "")).trim()
                    if (v.isNotEmpty()) optionsMap[k] = v
                }
                val keys = ansObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val normK = k.uppercase().trim()
                    if (!optionsMap.containsKey(normK)) {
                        optionsMap[normK] = ansObj.optString(k, "").trim()
                    }
                }
            }
        } else {
            listOf("A", "B", "C", "D").forEach { label ->
                val text = obj.optString("option$label", obj.optString("opt$label", obj.optString(label, obj.optString(label.lowercase(), "")))).trim()
                if (text.isNotEmpty()) optionsMap[label] = text
            }
        }
        return optionsMap
    }

    private fun isHierarchyPackageObject(obj: JSONObject): Boolean {
        val isSingleMcq = (obj.has("question") || obj.has("questionText") || obj.has("question_text") || obj.has("q") || obj.has("prompt") || obj.has("stem") || obj.has("text")) &&
            !obj.has("subtopics") && !obj.has("mcqs") && !obj.has("questions") && !obj.has("items") && !obj.has("units") && !obj.has("subtopic_groups") && !obj.has("question_bank")
        if (isSingleMcq) return false
        return obj.has("subtopics") || obj.has("topic") || obj.has("subject") || obj.has("title") || obj.has("subject_topic") || obj.has("topic_name") || obj.has("units") || obj.has("subtopic_groups") || obj.has("question_bank")
    }

    private fun validateSingleHierarchyPackage(obj: JSONObject): McqValidationResult {
        val rawTopic = obj.optString("topic", obj.optString("topic_name", obj.optString("subject_topic", obj.optString("title", obj.optString("name", ""))))).trim()
        val subArray = when {
            obj.has("subtopics") -> obj.optJSONArray("subtopics")
            obj.has("units") -> obj.optJSONArray("units")
            obj.has("subtopic_groups") -> obj.optJSONArray("subtopic_groups")
            else -> null
        }
        val hasSubtopics = subArray != null && subArray.length() > 0
        if (rawTopic.isEmpty() && !hasSubtopics) {
            return McqValidationResult(isValid = false, errorMessage = "Missing required 'topic' or 'title' field in hierarchy JSON.")
        }
        val topic = rawTopic.ifBlank { "Selected Topic" }
        val hasDirectMcqs = obj.has("mcqs") || obj.has("questions") || obj.has("items") || obj.has("question_bank")

        if (!hasSubtopics && !hasDirectMcqs) {
            return McqValidationResult(isValid = false, errorMessage = "Topic '$topic': Missing subtopics/units array and direct questions array.")
        }

        var totalMcqs = 0
        if (subArray != null) {
            for (s in 0 until subArray.length()) {
                val subItem = subArray.opt(s)
                if (subItem !is JSONObject) {
                    return McqValidationResult(isValid = false, errorMessage = "Topic '$topic': Subtopic at index ${s + 1} is not a valid JSON object.")
                }
                val subName = extractSubtopicName(subItem).ifBlank { subItem.optString("name", subItem.optString("heading", "Subtopic ${s + 1}")).trim() }
                if (subName.isEmpty()) {
                    return McqValidationResult(isValid = false, errorMessage = "Topic '$topic': Subtopic #${s + 1} is missing a subtopic name.")
                }

                val mcqsArr = when {
                    subItem.has("mcqs") -> subItem.optJSONArray("mcqs")
                    subItem.has("questions") -> subItem.optJSONArray("questions")
                    subItem.has("items") -> subItem.optJSONArray("items")
                    subItem.has("question_bank") -> subItem.optJSONArray("question_bank")
                    else -> null
                }

                if (mcqsArr == null || mcqsArr.length() == 0) {
                    return McqValidationResult(isValid = false, errorMessage = "Topic '$topic' → Subtopic '$subName': Has no MCQs.")
                }
                val subShuffleInfo = subItem.optJSONObject("shuffle_info") ?: subItem.optJSONObject("shuffleInfo")
                    ?: obj.optJSONObject("shuffle_info") ?: obj.optJSONObject("shuffleInfo")
                val subIndexBaseHint = detectOptionIndexBase(mcqsArr, subShuffleInfo)

                for (m in 0 until mcqsArr.length()) {
                    val mcqItem = mcqsArr.opt(m)
                    if (mcqItem !is JSONObject) {
                        return McqValidationResult(isValid = false, errorMessage = "Topic '$topic' → Subtopic '$subName' - MCQ #${m + 1}: Not a valid JSON object.")
                    }
                    val err = validateSingleMcqObj(mcqItem, m + 1, subtopicName = subName, topicName = topic, indexBaseHint = subIndexBaseHint)
                    if (err != null) {
                        return McqValidationResult(isValid = false, errorMessage = err)
                    }
                    totalMcqs++
                }
            }
        }

        if (hasDirectMcqs && subArray == null) {
            val mcqsArr = obj.optJSONArray("mcqs") ?: obj.optJSONArray("questions") ?: obj.optJSONArray("items") ?: obj.optJSONArray("question_bank")
            if (mcqsArr == null || mcqsArr.length() == 0) {
                return McqValidationResult(isValid = false, errorMessage = "Topic '$topic': Direct questions array is empty or not a valid JSON array.")
            }
            val shuffleInfo = obj.optJSONObject("shuffle_info") ?: obj.optJSONObject("shuffleInfo")
            val indexBaseHint = detectOptionIndexBase(mcqsArr, shuffleInfo)
            for (m in 0 until mcqsArr.length()) {
                val mcqItem = mcqsArr.opt(m)
                if (mcqItem !is JSONObject) {
                    return McqValidationResult(isValid = false, errorMessage = "Topic '$topic' - MCQ #${m + 1}: Not a valid JSON object.")
                }
                val err = validateSingleMcqObj(mcqItem, m + 1, subtopicName = "General", topicName = topic, indexBaseHint = indexBaseHint)
                if (err != null) return McqValidationResult(isValid = false, errorMessage = err)
                totalMcqs++
            }
        }

        val hierarchyText = buildString {
            append("Topic: $topic")
            if (subArray != null) append(" → ${subArray.length()} Subtopics/Units")
            append(" ($totalMcqs MCQs)")
        }

        return McqValidationResult(
            isValid = true,
            totalMcqs = totalMcqs,
            totalSubtopics = subArray?.length() ?: 0,
            hierarchyInfo = hierarchyText
        )
    }

    private fun validateSingleMcqObj(
        obj: JSONObject,
        index: Int,
        subtopicName: String? = null,
        topicName: String? = null,
        indexBaseHint: Int? = null
    ): String? {
        val topicPrefix = if (!topicName.isNullOrBlank()) "Topic '$topicName' → " else ""
        val prefix = if (!subtopicName.isNullOrBlank()) "${topicPrefix}Subtopic '$subtopicName' - MCQ #$index" else "${topicPrefix}MCQ #$index"
        val qId = extractQuestionId(obj)
        val idSuffix = if (qId.isNotBlank()) " (ID: $qId)" else ""

        val qText = extractQuestionText(obj)
        if (qText.isEmpty()) {
            return "$prefix$idSuffix: Missing or empty 'question' field."
        }

        // Check options
        val optionsMap = extractOptionsMap(obj)

        if (optionsMap.size < 2) {
            return "$prefix$idSuffix: Must provide at least 2 options, found ${optionsMap.size}."
        }

        val optObj = obj.optJSONObject("options")
        val optArr = obj.optJSONArray("options")
        if (optArr != null && optionsMap.size < optArr.length()) {
            return "$prefix$idSuffix: Incomplete options array contains blank option text."
        }
        if (optObj != null && optObj.length() >= 4) {
            val missingOptions = listOf("A", "B", "C", "D").filter { key ->
                !optionsMap.containsKey(key) || optionsMap[key]?.isBlank() == true
            }
            if (missingOptions.isNotEmpty()) {
                return "$prefix$idSuffix: Incomplete options. Missing: ${missingOptions.joinToString(", ")}."
            }
        }

        // Check answer and optional correct_option_index (supports both 0-based and 1-based with cross-validation)
        val rawAnswer = extractRawAnswer(obj)
        val idxPair = extractOptionIndexField(obj)

        if (idxPair != null) {
            val (_, idxErr) = resolveValidatedOptionKey(obj, optionsMap, indexBaseHint)
            if (idxErr != null) return "$prefix$idSuffix: $idxErr"
            return null
        }

        if (rawAnswer.isEmpty()) {
            return "$prefix$idSuffix: Missing 'answer' or 'correct_option_index' field."
        }

        val upper = rawAnswer.uppercase()
        val matchesKey = optionsMap.containsKey(upper)
        val normalizedRaw = normalizeOptionText(rawAnswer)
        val matchesText = optionsMap.values.any { v ->
            normalizeOptionText(v).equals(normalizedRaw, ignoreCase = true)
        }
        val isIndex = rawAnswer.toIntOrNull() != null
        val isPrefixed = Regex("""(?i)^(?:option|opt)?\s*[\(\[]?([A-D])[\)\]\.]?""").matches(rawAnswer)

        if (!matchesKey && !matchesText && !isIndex && !isPrefixed) {
            return "$prefix$idSuffix: Correct answer '$rawAnswer' does not match any of options A-D."
        }

        return null
    }

    fun parseJson(jsonString: String, targetAppId: String): SyllabusParseResult {
        try {
            val json = removeMetadata(jsonString.trimStart('\uFEFF').trim())
            if (json.startsWith("{")) {
                val jsonObj = JSONObject(json)
                if (isHierarchyPackageObject(jsonObj)) {
                    val pkg = parseSingleHierarchyPackage(jsonObj, targetAppId)
                    return SyllabusParseResult.HierarchyMcqs(listOf(pkg))
                }
                if (jsonObj.has("mcqs") || jsonObj.has("questions") || jsonObj.has("items")) {
                    val flatArr = jsonObj.optJSONArray("mcqs")
                        ?: jsonObj.optJSONArray("questions")
                        ?: jsonObj.optJSONArray("items")
                    if (flatArr == null || flatArr.length() == 0) {
                        return SyllabusParseResult.Error("Empty MCQ list")
                    }
                    val shuffleInfo = jsonObj.optJSONObject("shuffle_info") ?: jsonObj.optJSONObject("shuffleInfo")
                    val indexBaseHint = detectOptionIndexBase(flatArr, shuffleInfo)
                    val flatTopic = jsonObj.optString("topic", jsonObj.optString("topic_name", "")).trim()
                    val flatQuestions = (0 until flatArr.length()).mapNotNull { idx ->
                        flatArr.optJSONObject(idx)?.let { item ->
                            parseSingleMcqObject(
                                obj = item,
                                appId = targetAppId,
                                subjectName = "",
                                unitName = "",
                                topicName = flatTopic,
                                subtopicName = "",
                                shuffleInfo = shuffleInfo,
                                indexBaseHint = indexBaseHint
                            )
                        }
                    }
                    return SyllabusParseResult.FlatMcqs(flatQuestions)
                }
                if (jsonObj.has("subjects")) {
                    return parseSubjects(jsonObj.getJSONArray("subjects"), targetAppId)
                } else if (jsonObj.has("units")) {
                    return parseUnits(jsonObj.getJSONArray("units"), targetAppId)
                } else if (jsonObj.has("topics")) {
                    return parseTopics(jsonObj.getJSONArray("topics"), targetAppId)
                } else {
                    if (jsonObj.has("units")) return SyllabusParseResult.Subjects(listOf(parseSingleSubject(jsonObj, targetAppId)))
                    if (jsonObj.has("topics")) return SyllabusParseResult.Units(listOf(parseSingleUnit(jsonObj, targetAppId)))
                    return SyllabusParseResult.Topics(listOf(parseSingleTopic(jsonObj, targetAppId)))
                }
            } else if (json.startsWith("[")) {
                val jsonArray = JSONArray(json)
                if (jsonArray.length() == 0) return SyllabusParseResult.Error("Empty array")

                val firstObj = jsonArray.getJSONObject(0)
                if (isHierarchyPackageObject(firstObj)) {
                    val pkgs = (0 until jsonArray.length()).map {
                        parseSingleHierarchyPackage(jsonArray.getJSONObject(it), targetAppId)
                    }
                    return SyllabusParseResult.HierarchyMcqs(pkgs)
                } else if (firstObj.has("units")) {
                    return parseSubjects(jsonArray, targetAppId)
                } else if (firstObj.has("topics")) {
                    return parseUnits(jsonArray, targetAppId)
                } else if (firstObj.has("question") || firstObj.has("questionText")) {
                    val flatQuestions = (0 until jsonArray.length()).mapNotNull {
                        parseSingleMcqObject(jsonArray.getJSONObject(it), targetAppId, "", "", "", "")
                    }
                    return SyllabusParseResult.FlatMcqs(flatQuestions)
                } else {
                    return parseTopics(jsonArray, targetAppId)
                }
            }
            return SyllabusParseResult.Error("Invalid JSON format")
        } catch (e: Exception) {
            return SyllabusParseResult.Error("JSON Parsing Error: ${e.message}")
        }
    }

    fun parseSingleHierarchyPackage(obj: JSONObject, appId: String): HierarchyMcqPackage {
        val subjectName = obj.optString("subject", obj.optString("subject_name", obj.optString("name", "General Studies"))).trim()
        val unitName = obj.optString("unit", obj.optString("unit_name", "Unit 1")).trim()
        val unitNumber = obj.optInt("unit_number", obj.optInt("unitNumber", 1))
        val topicName = obj.optString("topic", obj.optString("topic_name", obj.optString("subject_topic", obj.optString("title", "General Topic")))).trim()
        val language = obj.optString("language", "English").trim()

        val subtopicsList = mutableListOf<SubtopicMcqPackage>()
        val subArray = when {
            obj.has("subtopics") -> obj.optJSONArray("subtopics")
            obj.has("units") -> obj.optJSONArray("units")
            obj.has("subtopic_groups") -> obj.optJSONArray("subtopic_groups")
            else -> null
        }
        if (subArray != null) {
            for (s in 0 until subArray.length()) {
                val subObj = subArray.getJSONObject(s)
                val subName = subObj.optString("subtopic", 
                    subObj.optString("subtopic_name", 
                    subObj.optString("name", 
                    subObj.optString("heading", "Subtopic ${s + 1}")))).trim()
                
                val mcqsArray = when {
                    subObj.has("mcqs") -> subObj.optJSONArray("mcqs")
                    subObj.has("questions") -> subObj.optJSONArray("questions")
                    subObj.has("items") -> subObj.optJSONArray("items")
                    subObj.has("question_bank") -> subObj.optJSONArray("question_bank")
                    else -> null
                }

                val questionsList = mutableListOf<Question>()
                val subShuffleInfo = subObj.optJSONObject("shuffle_info") ?: subObj.optJSONObject("shuffleInfo")
                    ?: obj.optJSONObject("shuffle_info") ?: obj.optJSONObject("shuffleInfo")
                val subIndexBase = if (mcqsArray != null && mcqsArray.length() > 0) {
                    detectOptionIndexBase(mcqsArray, subShuffleInfo)
                } else null
                if (mcqsArray != null) {
                    for (m in 0 until mcqsArray.length()) {
                        val mcqObj = mcqsArray.getJSONObject(m)
                        val q = parseSingleMcqObject(
                            obj = mcqObj,
                            appId = appId,
                            subjectName = subjectName,
                            unitName = unitName,
                            topicName = topicName,
                            subtopicName = subName,
                            defaultLanguage = language,
                            shuffleInfo = subShuffleInfo,
                            indexBaseHint = subIndexBase
                        )
                        if (q != null) {
                            questionsList.add(q)
                        }
                    }
                }
                subtopicsList.add(SubtopicMcqPackage(subtopicName = subName, questions = questionsList))
            }
        }

        // Handle direct MCQ arrays at topic level (without explicit subtopics/units)
        val directMcqsArray = when {
            obj.has("mcqs") -> obj.optJSONArray("mcqs")
            obj.has("questions") -> obj.optJSONArray("questions")
            obj.has("items") -> obj.optJSONArray("items")
            obj.has("question_bank") -> obj.optJSONArray("question_bank")
            else -> null
        }
        val shuffleInfo = obj.optJSONObject("shuffle_info") ?: obj.optJSONObject("shuffleInfo")
        if (directMcqsArray != null && directMcqsArray.length() > 0 && subArray == null) {
            val directIndexBase = detectOptionIndexBase(directMcqsArray, shuffleInfo)
            val directQuestions = mutableListOf<Question>()
            for (m in 0 until directMcqsArray.length()) {
                val mcqObj = directMcqsArray.getJSONObject(m)
                val q = parseSingleMcqObject(
                    obj = mcqObj,
                    appId = appId,
                    subjectName = subjectName,
                    unitName = unitName,
                    topicName = topicName,
                    subtopicName = "General",
                    defaultLanguage = language,
                    shuffleInfo = shuffleInfo,
                    indexBaseHint = directIndexBase
                )
                if (q != null) directQuestions.add(q)
            }
            if (directQuestions.isNotEmpty()) {
                subtopicsList.add(SubtopicMcqPackage(subtopicName = "General", questions = directQuestions))
            }
        }

        return HierarchyMcqPackage(
            subjectName = subjectName,
            unitName = unitName,
            unitNumber = unitNumber,
            topicName = topicName,
            language = language,
            subtopicPackages = subtopicsList
        )
    }

    fun parseSingleMcqObject(
        obj: JSONObject,
        appId: String,
        subjectName: String,
        unitName: String,
        topicName: String,
        subtopicName: String,
        defaultLanguage: String = "English",
        shuffleInfo: JSONObject? = null,
        indexBaseHint: Int? = null
    ): Question? {
        val questionText = extractQuestionText(obj)
        if (questionText.isEmpty()) return null

        val subtopicFromObj = extractSubtopicName(obj)
        val subtopic = if (subtopicName.isNotBlank()) subtopicName else subtopicFromObj
        val language = obj.optString("language", defaultLanguage)
        var explanation = obj.optString(
            "explanation",
            obj.optString("explanationText", obj.optString("solution", obj.optString("desc", "")))
        ).trim()

        val optionsMap = extractOptionsMap(obj)

        // Parse right answer (supports correct_answer text, A-D keys, AND 0-based / 1-based correct_option_index)
        val rawAnswer = extractRawAnswer(obj)
        val idxPair = extractOptionIndexField(obj)

        var correctOptionKey = "A"
        var fullTextAnswer = rawAnswer

        if (idxPair != null) {
            val (resolvedKey, _) = resolveValidatedOptionKey(obj, optionsMap, indexBaseHint)
            if (resolvedKey != null) {
                correctOptionKey = resolvedKey
                fullTextAnswer = optionsMap[resolvedKey] ?: rawAnswer
            } else if (rawAnswer.isNotEmpty()) {
                val normRaw = normalizeOptionText(rawAnswer)
                val matchedEntry = optionsMap.entries.find { normalizeOptionText(it.value).equals(normRaw, ignoreCase = true) }
                if (matchedEntry != null) {
                    correctOptionKey = matchedEntry.key
                    fullTextAnswer = matchedEntry.value
                }
            }
        } else if (rawAnswer.isNotEmpty()) {
            val upper = rawAnswer.uppercase()
            if (optionsMap.containsKey(upper)) {
                correctOptionKey = upper
                fullTextAnswer = optionsMap[upper] ?: rawAnswer
            } else {
                val normalizedRaw = normalizeOptionText(rawAnswer)
                val matchedEntry = optionsMap.entries.find { entry ->
                    normalizeOptionText(entry.value).equals(normalizedRaw, ignoreCase = true)
                }
                if (matchedEntry != null) {
                    correctOptionKey = matchedEntry.key
                    fullTextAnswer = matchedEntry.value
                } else {
                    val letterMatch = Regex("""(?i)^(?:option|opt)?\s*[\(\[]?([A-D])[\)\]\.]?""").find(rawAnswer)
                    val extractedLetter = letterMatch?.groupValues?.getOrNull(1)?.uppercase()
                    if (extractedLetter != null && optionsMap.containsKey(extractedLetter)) {
                        correctOptionKey = extractedLetter
                        fullTextAnswer = optionsMap[extractedLetter] ?: rawAnswer
                    } else {
                        val num = rawAnswer.toIntOrNull()
                        if (num != null) {
                            correctOptionKey = when (num) {
                                0, 1 -> "A"
                                2 -> "B"
                                3 -> "C"
                                4 -> "D"
                                else -> "A"
                            }
                            fullTextAnswer = optionsMap[correctOptionKey] ?: rawAnswer
                        }
                    }
                }
            }
        }

        // Preserve original question ID exactly as given in the JSON (e.g. sat_sub01_q01)
        val rawId = obj.optString("id", obj.optString("mcq_id", obj.optString("q_id", obj.optString("question_id", obj.optString("qid", obj.optString("questionId", obj.optString("code", ""))))))).trim()
        val questionId = if (rawId.isNotBlank()) rawId else "mcq-${UUID.randomUUID().toString().take(8)}"

        val contentHash = calculateQuestionHash(questionText, optionsMap)

        if (explanation.isBlank() && fullTextAnswer.isNotBlank() && fullTextAnswer != correctOptionKey) {
            explanation = "Answer: Option $correctOptionKey ($fullTextAnswer)"
        }

        val qHighlights = parseHighlightsFromJsonArray(obj.optJSONArray("questionHighlights") ?: obj.optJSONArray("question_highlights") ?: obj.optJSONArray("highlights"))
        val expHighlights = parseHighlightsFromJsonArray(obj.optJSONArray("explanationHighlights") ?: obj.optJSONArray("explanation_highlights"))

        val categoryValue = obj.optString("category", "").trim()
        val parsedTags = mutableListOf<String>()
        val tagsArr = obj.optJSONArray("tags") ?: obj.optJSONArray("categories")
        if (tagsArr != null) {
            for (i in 0 until tagsArr.length()) {
                val t = tagsArr.optString(i, "").trim()
                if (t.isNotBlank() && t !in parsedTags) parsedTags.add(t)
            }
        } else {
            val tagsStr = obj.optString("tags", obj.optString("categories", "")).trim()
            if (tagsStr.isNotBlank()) {
                tagsStr.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach {
                    if (it !in parsedTags) parsedTags.add(it)
                }
            }
        }
        if (categoryValue.isNotBlank() && parsedTags.none { it.equals(categoryValue, ignoreCase = true) }) {
            parsedTags.add(0, categoryValue)
        }

        val sourceVal = obj.optString("source", "").trim().ifBlank { null }
        val yearVal = obj.optString("year", "").trim().ifBlank { null }
        val examVal = obj.optString("exam", "").trim().ifBlank { null }
        val questionTypeVal = obj.optString(
            "questionType",
            obj.optString("question_type", "SINGLE_CHOICE")
        ).trim().ifBlank { "SINGLE_CHOICE" }
        val marksVal = obj.optDouble("marks", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val negMarksVal = obj.optDouble(
            "negativeMarks",
            obj.optDouble("negative_marks", 0.33)
        ).takeIf { it.isFinite() && it >= 0.0 } ?: 0.33
        val customSetName = obj.optString("setName", obj.optString("set_name", obj.optString("set", ""))).trim()
        val customLevel = obj.optString("contentLevel", obj.optString("content_level", "SUBTOPIC")).trim().ifBlank { "SUBTOPIC" }
        val resolvedTopicLabel = topicName.ifBlank {
            obj.optString("topic", obj.optString("topicName", obj.optString("topic_name", ""))).trim()
        }

        val customFieldsMap = buildMap {
            if (fullTextAnswer.isNotBlank()) put("fullTextAnswer", fullTextAnswer)
            if (categoryValue.isNotBlank()) put("category", categoryValue)
            if (resolvedTopicLabel.isNotBlank()) put("topic", resolvedTopicLabel)
            if (customSetName.isNotBlank()) put("setName", customSetName)
            if (idxPair != null) {
                put("correctOptionIndexRaw", idxPair.second?.toString().orEmpty())
                if (indexBaseHint != null) put("detectedIndexing", "${indexBaseHint}-based")
            }
            val declaredBase = declaredShuffleIndexBase(shuffleInfo)
            if (shuffleInfo != null) {
                if (shuffleInfo.has("options_shuffled")) put("optionsShuffled", shuffleInfo.optBoolean("options_shuffled").toString())
                if (shuffleInfo.has("answer_indices_recalculated")) put("answerIndicesRecalculated", shuffleInfo.optBoolean("answer_indices_recalculated").toString())
                val declaredIndexing = shuffleInfo.optString("indexing", "").trim()
                if (declaredIndexing.isNotBlank()) put("declaredIndexing", declaredIndexing)
                if (declaredBase != null && indexBaseHint != null && declaredBase != indexBaseHint) {
                    put("shuffleIndexingWarning", "shuffle_info declares '$declaredIndexing' but question indices are ${indexBaseHint}-based (validated via correct_answer).")
                }
            }
        }

        val parsedLanguages = mutableMapOf<String, com.example.model.LocalizedQuestionContent>()
        if (obj.has("languages")) {
            val langsObj = obj.optJSONObject("languages")
            if (langsObj != null) {
                val iter = langsObj.keys()
                while (iter.hasNext()) {
                    val lCode = iter.next().trim().lowercase()
                    val lObj = langsObj.optJSONObject(lCode)
                    if (lObj != null) {
                        val qText = lObj.optString("question", "")
                        val optMap = mutableMapOf<String, String>()
                        val optsJson = lObj.optJSONObject("options")
                        if (optsJson != null) {
                            listOf("A", "B", "C", "D").forEach { k ->
                                if (optsJson.has(k)) optMap[k] = optsJson.optString(k, "")
                            }
                        }
                        val expText = lObj.optString("explanation", "")
                        val isVer = lObj.optBoolean("is_verified", lObj.optBoolean("isVerified", false))
                        parsedLanguages[lCode] = com.example.model.LocalizedQuestionContent(
                            question = qText,
                            options = optMap,
                            explanation = expText,
                            isVerified = isVer
                        )
                    }
                }
            }
        }

        return Question(
            id = questionId,
            appId = appId,
            subjectId = obj.optString("subjectId", obj.optString("subject_id", "")),
            unitId = obj.optString("unitId", obj.optString("unit_id", "")),
            topicId = obj.optString("topicId", obj.optString("topic_id", "")),
            contentLevel = customLevel,
            subtopic = subtopic,
            questionText = questionText,
            options = optionsMap,
            correctOption = correctOptionKey,
            explanation = explanation.ifBlank { null },
            source = sourceVal,
            tags = parsedTags,
            year = yearVal,
            exam = examVal,
            questionType = questionTypeVal,
            marks = marksVal,
            negativeMarks = negMarksVal,
            customFields = customFieldsMap,
            contentHash = contentHash,
            setName = when {
                customSetName.isNotBlank() -> customSetName
                subtopic.isNotBlank() -> subtopic
                else -> "Set 1"
            },
            difficulty = obj.optString("difficulty", "Medium"),
            language = language,
            isActive = true,
            questionHighlights = qHighlights,
            explanationHighlights = expHighlights,
            languages = parsedLanguages
        )
    }

    data class DuplicateQuestionIdAnalysis(
        val duplicateIdsInFile: List<String>,
        val duplicateIdsInDatabase: List<String>,
        val duplicateHashesInDatabase: Int
    ) {
        val hasAnyDuplicates: Boolean
            get() = duplicateIdsInFile.isNotEmpty() || duplicateIdsInDatabase.isNotEmpty() || duplicateHashesInDatabase > 0
    }

    /**
     * Checks duplicate question IDs both inside the uploaded JSON file and against the existing
     * scoped App database, respecting exact topic/unit/subject scoping rules.
     */
    fun analyzeDuplicateQuestionIds(
        questions: List<Question>,
        existingQuestions: List<Question>,
        targetAppId: String,
        targetTopicId: String = ""
    ): DuplicateQuestionIdAnalysis {
        val seenIds = mutableSetOf<String>()
        val inFileDups = linkedSetOf<String>()
        val inDbDups = linkedSetOf<String>()
        var dbHashDupCount = 0

        val appExisting = existingQuestions.filter { it.appId.equals(targetAppId, ignoreCase = true) }
        val existingIds = appExisting.map { it.id.trim().lowercase() }.toSet()
        val existingHashes = appExisting.mapNotNull { it.contentHash }.toSet()

        questions.forEach { q ->
            val rawId = q.id.trim()
            val normalizedRaw = rawId.lowercase()
            if (rawId.isNotBlank() && !rawId.startsWith("mcq-")) {
                if (!seenIds.add(normalizedRaw)) {
                    inFileDups.add(rawId)
                }
                val scopedId = if (targetTopicId.isNotBlank() && !rawId.startsWith("${targetTopicId}_")) {
                    "${targetTopicId}_$rawId"
                } else rawId
                if (normalizedRaw in existingIds || scopedId.lowercase() in existingIds) {
                    inDbDups.add(rawId)
                }
            }
            val hash = q.contentHash ?: calculateQuestionHash(q.questionText, q.options)
            if (hash in existingHashes) {
                dbHashDupCount++
            }
        }

        return DuplicateQuestionIdAnalysis(
            duplicateIdsInFile = inFileDups.toList(),
            duplicateIdsInDatabase = inDbDups.toList(),
            duplicateHashesInDatabase = dbHashDupCount
        )
    }

    private fun parseHighlightsFromJsonArray(arr: JSONArray?): List<HighlightRange> {
        return emptyList()
    }

    private fun parseSubjects(array: JSONArray, appId: String): SyllabusParseResult.Subjects {
        val list = mutableListOf<Subject>()
        for (i in 0 until array.length()) {
            list.add(parseSingleSubject(array.getJSONObject(i), appId))
        }
        return SyllabusParseResult.Subjects(list)
    }

    private fun parseUnits(array: JSONArray, appId: String): SyllabusParseResult.Units {
        val list = mutableListOf<UnitModel>()
        for (i in 0 until array.length()) {
            list.add(parseSingleUnit(array.getJSONObject(i), appId))
        }
        return SyllabusParseResult.Units(list)
    }

    private fun parseTopics(array: JSONArray, appId: String): SyllabusParseResult.Topics {
        val list = mutableListOf<TopicModel>()
        for (i in 0 until array.length()) {
            list.add(parseSingleTopic(array.getJSONObject(i), appId))
        }
        return SyllabusParseResult.Topics(list)
    }

    private fun parseSingleSubject(obj: JSONObject, appId: String): Subject {
        val units = if (obj.has("units")) {
            val uArray = obj.getJSONArray("units")
            (0 until uArray.length()).map { parseSingleUnit(uArray.getJSONObject(it), appId) }
        } else emptyList()

        val parsedCategories = mutableListOf<String>()
        if (obj.has("categories")) {
            val catArr = obj.optJSONArray("categories")
            if (catArr != null) {
                for (k in 0 until catArr.length()) {
                    parsedCategories.add(catArr.optString(k, ""))
                }
            }
        }

        return Subject(
            id = obj.optString("id", "subj-${UUID.randomUUID()}"),
            appId = appId,
            name = obj.optString("name", "Untitled Subject"),
            category = obj.optString("category", "prelims"),
            categories = parsedCategories.filter { it.isNotBlank() },
            icon = obj.optString("icon", "BookOpen"),
            imageUrl = obj.optString("imageUrl", ""),
            heroQuote = obj.optString("heroQuote", ""),
            color = obj.optString("color", "from-blue-600 to-blue-800"),
            units = units
        )
    }

    private fun parseSingleUnit(obj: JSONObject, appId: String): UnitModel {
        val topics = if (obj.has("topics")) {
            val tArray = obj.getJSONArray("topics")
            (0 until tArray.length()).map { parseSingleTopic(tArray.getJSONObject(it), appId) }
        } else emptyList()

        return UnitModel(
            id = obj.optString("id", "unit-${UUID.randomUUID()}"),
            appId = appId,
            name = obj.optString("name", "Untitled Unit"),
            unitNumber = obj.optInt("unitNumber", 1),
            subtitle = obj.optString("subtitle", ""),
            tagline = obj.optString("tagline", ""),
            quote = obj.optString("quote", ""),
            slogan = obj.optString("slogan", ""),
            description = obj.optString("description", ""),
            imageUrl = obj.optString("imageUrl", ""),
            estimatedMcqs = obj.optString("estimatedMcqs", ""),
            completionPercentage = if (obj.has("completionPercentage")) obj.optInt("completionPercentage") else 0,
            topics = topics
        )
    }

    private fun parseSingleTopic(obj: JSONObject, appId: String): TopicModel {
        val subtopics = if (obj.has("subtopics")) {
            val sArray = obj.getJSONArray("subtopics")
            (0 until sArray.length()).map { sArray.getString(it) }
        } else emptyList()

        return TopicModel(
            id = obj.optString("id", "topic-${UUID.randomUUID()}"),
            appId = appId,
            name = obj.optString("name", "Untitled Topic"),
            subtitle = obj.optString("subtitle", ""),
            tagBadge = obj.optString("tagBadge", ""),
            description = obj.optString("description", ""),
            imageUrl = obj.optString("imageUrl", ""),
            estimatedMcqs = obj.optString("estimatedMcqs", ""),
            practiceSetsCount = obj.optInt("practiceSetsCount", 3),
            difficulty = obj.optString("difficulty", "Medium"),
            completionPercentage = if (obj.has("completionPercentage")) obj.optInt("completionPercentage") else 0,
            notesContent = obj.optString("notesContent", "").ifBlank { obj.optString("theoryContent", "") },
            subtopics = subtopics,
            showMcq = if (obj.has("showMcq")) obj.optBoolean("showMcq", true) else true,
            showTheory = if (obj.has("showTheory")) obj.optBoolean("showTheory", true) else true,
            showPdf = if (obj.has("showPdf")) obj.optBoolean("showPdf", true) else true,
            mcqPublished = if (obj.has("mcqPublished")) obj.optBoolean("mcqPublished", true) else true,
            theoryPublished = if (obj.has("theoryPublished")) obj.optBoolean("theoryPublished", true) else true,
            pdfPublished = if (obj.has("pdfPublished")) obj.optBoolean("pdfPublished", true) else true,
            theoryContent = obj.optString("theoryContent", "").ifBlank { obj.optString("notesContent", "") },
            theoryUrl = obj.optString("theoryUrl", ""),
            theoryTitle = obj.optString("theoryTitle", "")
        )
    }
}

