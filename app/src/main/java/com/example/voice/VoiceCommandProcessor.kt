package com.example.voice

import com.example.voice.model.PronunciationResult
import com.example.voice.model.VoiceAnswerParseResult
import com.example.voice.model.VoiceCommandIntent
import com.example.voice.model.VoiceCommandType
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic voice command parser, MCQ answer resolver, and pronunciation evaluator.
 * Runs completely on-device with zero network requirement so hands-free commands respond instantaneously.
 */
object VoiceCommandProcessor {

    private val optionPrefixRegex = Regex("""^(?:option|answer|choice|select|pick|choose|number)?\s*([a-dA-D]|[1-4])\b.*""")

    fun parseCommand(rawTranscript: String): VoiceCommandIntent {
        val cleaned = normalizeText(rawTranscript)
        if (cleaned.isBlank()) {
            return VoiceCommandIntent(
                type = VoiceCommandType.UNKNOWN,
                rawTranscript = rawTranscript,
                confidence = 0f,
                ambiguityReason = "No speech detected."
            )
        }

        // Exact & phrase-based command intents ordered by specificity
        return when {
            containsAny(cleaned, listOf("exit voice", "close voice", "leave voice mode", "quit voice")) ->
                VoiceCommandIntent(VoiceCommandType.EXIT_VOICE_MODE, rawTranscript, 0.95f, requiresConfirmation = true)

            containsAny(cleaned, listOf("stop audio", "stop playing", "stop reading", "stop voice", "halt audio")) ->
                VoiceCommandIntent(VoiceCommandType.STOP_AUDIO, rawTranscript, 0.95f, requiresConfirmation = true)

            containsAny(cleaned, listOf("pause audio", "pause reading", "pause lesson", "pause")) ->
                VoiceCommandIntent(VoiceCommandType.PAUSE_AUDIO, rawTranscript, 0.95f)

            containsAny(cleaned, listOf("resume audio", "resume reading", "continue audio", "play audio", "resume")) ->
                VoiceCommandIntent(VoiceCommandType.RESUME_AUDIO, rawTranscript, 0.92f)

            containsAny(cleaned, listOf("confirm answer", "submit answer", "confirm selection", "yes confirm", "lock answer", "confirm")) ->
                VoiceCommandIntent(VoiceCommandType.CONFIRM_ANSWER, rawTranscript, 0.93f)

            containsAny(cleaned, listOf("cancel selection", "clear answer", "change answer", "cancel answer")) ->
                VoiceCommandIntent(VoiceCommandType.CANCEL_SELECTION, rawTranscript, 0.92f)

            containsAny(cleaned, listOf("repeat explanation", "explain again", "read explanation again")) ->
                VoiceCommandIntent(VoiceCommandType.REPEAT_EXPLANATION, rawTranscript, 0.94f)

            containsAny(cleaned, listOf("explain answer", "explain this", "why is that", "explanation", "explain")) ->
                VoiceCommandIntent(VoiceCommandType.EXPLAIN_ANSWER, rawTranscript, 0.90f)

            containsAny(cleaned, listOf("read options", "speak options", "what are the options", "options please")) ->
                VoiceCommandIntent(VoiceCommandType.READ_OPTIONS, rawTranscript, 0.95f)

            containsAny(cleaned, listOf("previous question", "prev question", "go back", "previous")) ->
                VoiceCommandIntent(VoiceCommandType.PREVIOUS_QUESTION, rawTranscript, 0.94f)

            containsAny(cleaned, listOf("next question", "skip question", "move next", "next")) ->
                VoiceCommandIntent(VoiceCommandType.NEXT_QUESTION, rawTranscript, 0.94f)

            containsAny(cleaned, listOf("repeat question", "read again", "say again", "repeat")) ->
                VoiceCommandIntent(VoiceCommandType.REPEAT_QUESTION, rawTranscript, 0.92f)

            containsAny(cleaned, listOf("ask tutor", "ai tutor", "ask ai", "have a doubt")) ->
                VoiceCommandIntent(VoiceCommandType.ASK_AI_TUTOR, rawTranscript, 0.90f)

            containsAny(cleaned, listOf("switch to english", "english language", "speak in english")) ->
                VoiceCommandIntent(VoiceCommandType.SWITCH_LANGUAGE_PRIMARY, rawTranscript, 0.94f)

            containsAny(cleaned, listOf("switch language", "change language", "regional language", "hindi", "telugu", "tamil", "kannada", "malayalam", "marathi", "bengali", "gujarati", "odia", "punjabi")) ->
                VoiceCommandIntent(VoiceCommandType.SWITCH_LANGUAGE_SECONDARY, rawTranscript, 0.90f)

            containsAny(cleaned, listOf("faster", "increase speed", "speed up", "speak faster")) ->
                VoiceCommandIntent(VoiceCommandType.INCREASE_SPEED, rawTranscript, 0.92f)

            containsAny(cleaned, listOf("slower", "decrease speed", "slow down", "speak slower")) ->
                VoiceCommandIntent(VoiceCommandType.DECREASE_SPEED, rawTranscript, 0.92f)

            else -> {
                val letter = extractStandaloneOptionLetter(cleaned)
                when (letter) {
                    "A" -> VoiceCommandIntent(VoiceCommandType.SELECT_OPTION_A, rawTranscript, 0.90f, requiresConfirmation = true, extractedOptionLetter = "A")
                    "B" -> VoiceCommandIntent(VoiceCommandType.SELECT_OPTION_B, rawTranscript, 0.90f, requiresConfirmation = true, extractedOptionLetter = "B")
                    "C" -> VoiceCommandIntent(VoiceCommandType.SELECT_OPTION_C, rawTranscript, 0.90f, requiresConfirmation = true, extractedOptionLetter = "C")
                    "D" -> VoiceCommandIntent(VoiceCommandType.SELECT_OPTION_D, rawTranscript, 0.90f, requiresConfirmation = true, extractedOptionLetter = "D")
                    else -> VoiceCommandIntent(VoiceCommandType.UNKNOWN, rawTranscript, 0.35f)
                }
            }
        }
    }

    /**
     * Parses spoken MCQ answers supporting letter commands ("Option A", "B", "third option")
     * AND spoken option content matching ("Dr Ambedkar", "Fundamental Rights").
     * Always sets ambiguity flags cleanly when multiple options match closely.
     * LABEL HIDING: When voice-reading explanations, the machine must NOT read
     * the labels 'Answer', 'Option A', 'Option B', 'Option C', 'Option D'.
     * The matched option letter is valid, but the TTS synthesis layer must filter
     * out these label words from the spoken explanation text.
     */
    fun parseMcqAnswer(
        rawTranscript: String,
        options: Map<String, String>
    ): VoiceAnswerParseResult {
        val cleaned = normalizeText(rawTranscript)
        if (cleaned.isBlank()) {
            return VoiceAnswerParseResult(isAmbiguous = true, rawTranscript = rawTranscript)
        }

        // 1. Check direct spoken option letter / ordinal ("option A", "answer b", "first option", "c")
        val directLetter = extractStandaloneOptionLetter(cleaned)
        if (directLetter != null && options.containsKey(directLetter)) {
            return VoiceAnswerParseResult(
                matchedOptionLetter = directLetter,
                matchedOptionText = options[directLetter].orEmpty(),
                isAmbiguous = false,
                candidateLetters = listOf(directLetter),
                confidence = 0.95f,
                rawTranscript = rawTranscript
            )
        }

        // 2. Match against actual spoken option text values
        val scoredOptions = options.entries.map { (letter, optText) ->
            val normOpt = normalizeText(optText)
            val similarity = calculateTextSimilarity(cleaned, normOpt)
            val containsMatch = normOpt.isNotBlank() && (cleaned.contains(normOpt) || normOpt.contains(cleaned))
            val score = if (containsMatch && cleaned.length >= 3) max(similarity, 0.85f) else similarity
            Triple(letter.uppercase(Locale.ROOT), optText, score)
        }.sortedByDescending { it.third }

        val top = scoredOptions.firstOrNull()
        val runnerUp = scoredOptions.getOrNull(1)

        if (top == null || top.third < 0.48f) {
            return VoiceAnswerParseResult(
                matchedOptionLetter = null,
                isAmbiguous = true,
                candidateLetters = scoredOptions.filter { it.third >= 0.35f }.map { it.first },
                confidence = top?.third ?: 0f,
                rawTranscript = rawTranscript
            )
        }

        val closeRunnerUp = runnerUp != null && (top.third - runnerUp.third) < 0.12f && runnerUp.third >= 0.45f
        return VoiceAnswerParseResult(
            matchedOptionLetter = if (closeRunnerUp) null else top.first,
            matchedOptionText = if (closeRunnerUp) null else top.second,
            isAmbiguous = closeRunnerUp,
            candidateLetters = if (closeRunnerUp) listOf(top.first, runnerUp!!.first) else listOf(top.first),
            confidence = top.third,
            rawTranscript = rawTranscript
        )
    }

    fun evaluatePronunciation(
        targetTerm: String,
        spokenTranscript: String
    ): PronunciationResult {
        val normTarget = normalizeText(targetTerm)
        val normSpoken = normalizeText(spokenTranscript)
        if (normTarget.isBlank() || normSpoken.isBlank()) {
            return PronunciationResult(
                targetTerm = targetTerm,
                spokenTranscript = spokenTranscript,
                similarityScorePercent = 0,
                isMatch = false,
                feedback = "Please tap Speak and pronounce \"$targetTerm\" clearly."
            )
        }
        val similarity = calculateTextSimilarity(normTarget, normSpoken)
        val scorePercent = (similarity * 100f).toInt().coerceIn(0, 100)
        val isMatch = scorePercent >= 72
        val feedback = when {
            scorePercent >= 90 -> "Excellent pronunciation! Crystal clear delivery."
            scorePercent >= 72 -> "Good attempt! Recognized closely as \"$spokenTranscript\"."
            scorePercent >= 45 -> "Almost there — listen slowly once and repeat \"$targetTerm\"."
            else -> "Heard \"$spokenTranscript\". Tap Listen to hear \"$targetTerm\" again."
        }
        return PronunciationResult(
            targetTerm = targetTerm,
            spokenTranscript = spokenTranscript,
            similarityScorePercent = scorePercent,
            isMatch = isMatch,
            feedback = feedback
        )
    }

    private fun extractStandaloneOptionLetter(cleaned: String): String? {
        if (cleaned == "a" || cleaned == "eh" || cleaned == "hey" || cleaned == "option a" || cleaned == "answer a" || cleaned == "first" || cleaned == "first option" || cleaned == "option one" || cleaned == "option 1" || cleaned == "1") return "A"
        if (cleaned == "b" || cleaned == "bee" || cleaned == "be" || cleaned == "option b" || cleaned == "answer b" || cleaned == "second" || cleaned == "second option" || cleaned == "option two" || cleaned == "option 2" || cleaned == "2") return "B"
        if (cleaned == "c" || cleaned == "see" || cleaned == "sea" || cleaned == "option c" || cleaned == "answer c" || cleaned == "third" || cleaned == "third option" || cleaned == "option three" || cleaned == "option 3" || cleaned == "3") return "C"
        if (cleaned == "d" || cleaned == "dee" || cleaned == "option d" || cleaned == "answer d" || cleaned == "fourth" || cleaned == "fourth option" || cleaned == "option four" || cleaned == "option 4" || cleaned == "4") return "D"

        val regexMatch = optionPrefixRegex.matchEntire(cleaned)
        if (regexMatch != null) {
            return when (regexMatch.groupValues[1].uppercase(Locale.ROOT)) {
                "A", "1" -> "A"
                "B", "2" -> "B"
                "C", "3" -> "C"
                "D", "4" -> "D"
                else -> null
            }
        }

        val tokens = cleaned.split(" ").filter { it.isNotBlank() }
        if (tokens.size <= 3) {
            if ("option" in tokens || "answer" in tokens || "choice" in tokens || "select" in tokens) {
                if ("a" in tokens) return "A"
                if ("b" in tokens) return "B"
                if ("c" in tokens) return "C"
                if ("d" in tokens) return "D"
            }
        }
        return null
    }

    private fun containsAny(cleaned: String, phrases: List<String>): Boolean {
        return phrases.any { phrase ->
            cleaned == phrase || cleaned.contains(phrase)
        }
    }

    private fun normalizeText(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun calculateTextSimilarity(a: String, b: String): Float {
        if (a == b) return 1f
        if (a.isBlank() || b.isBlank()) return 0f

        val tokensA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotBlank() }.toSet()
        val intersection = tokensA.intersect(tokensB).size.toFloat()
        val union = tokensA.union(tokensB).size.coerceAtLeast(1).toFloat()
        val jaccard = intersection / union

        val maxLen = max(a.length, b.length)
        val dist = levenshtein(a, b)
        val editSim = (maxLen - dist).toFloat() / maxLen.toFloat()

        return (0.55f * editSim + 0.45f * jaccard).coerceIn(0f, 1f)
    }

    private fun levenshtein(lhs: String, rhs: String): Int {
        val m = lhs.length
        val n = rhs.length
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (lhs[i - 1] == rhs[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[n]
    }
}
