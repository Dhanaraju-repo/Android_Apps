package com.example.util

import android.content.Context
import com.example.model.TerminologyGlossaryEntry
import com.example.model.TranslationMemoryEntry
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.Locale

/**
 * Manages domain-specific Terminology Dictionaries (Glossaries) and persistent
 * Translation Memory (TM) for consistent, fast, accurate exam translations.
 */
object TranslationMemoryAndGlossaryManager {

    private const val PREFS_NAME = "learning_academy_tm_glossary_v1"
    private const val KEY_GLOSSARY = "glossary_entries"
    private const val KEY_MEMORY = "translation_memory_entries"
    private const val MAX_MEMORY_ENTRIES = 1500
    private val gson = Gson()

    @Volatile
    private var appContext: Context? = null

    private val defaultSeedGlossary: List<TerminologyGlossaryEntry> = listOf(
        TerminologyGlossaryEntry("seed_te_1", "Fundamental Rights", "ప్రాథమిక హక్కులు", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_2", "Directive Principles of State Policy", "ఆదేశిక సూత్రాలు", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_3", "Constitutional Amendment", "రాజ్యాంగ సవరణ", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_4", "Election Commission", "ఎన్నికల సంఘం", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_5", "Panchayati Raj", "పంచాయతీ రాజ్", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_6", "Fiscal Deficit", "ద్రవ్య లోటు", "te", "Economy"),
        TerminologyGlossaryEntry("seed_te_7", "Reserve Bank of India", "భారతీయ రిజర్వ్ బ్యాంక్", "te", "Economy"),
        TerminologyGlossaryEntry("seed_te_8", "Gross Domestic Product", "స్థూల దేశీయ ఉత్పత్తి", "te", "Economy"),
        TerminologyGlossaryEntry("seed_te_9", "Inflation", "ద్రవ్యోల్బణం", "te", "Economy"),
        TerminologyGlossaryEntry("seed_te_10", "Supreme Court", "సుప్రీం కోర్టు", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_11", "High Court", "హైకోర్టు", "te", "Polity"),
        TerminologyGlossaryEntry("seed_te_12", "Governor", "గవర్నర్", "te", "Polity"),
        TerminologyGlossaryEntry("seed_hi_1", "Fundamental Rights", "मौलिक अधिकार", "hi", "Polity"),
        TerminologyGlossaryEntry("seed_hi_2", "Directive Principles of State Policy", "राज्य के नीति निदेशक तत्व", "hi", "Polity"),
        TerminologyGlossaryEntry("seed_hi_3", "Constitutional Amendment", "संवैधानिक संशोधन", "hi", "Polity"),
        TerminologyGlossaryEntry("seed_hi_4", "Election Commission", "निर्वाचन आयोग", "hi", "Polity"),
        TerminologyGlossaryEntry("seed_hi_5", "Panchayati Raj", "पंचायती राज", "hi", "Polity"),
        TerminologyGlossaryEntry("seed_hi_6", "Fiscal Deficit", "राजकोषीय घाटा", "hi", "Economy"),
        TerminologyGlossaryEntry("seed_hi_7", "Reserve Bank of India", "भारतीय रिज़र्व बैंक", "hi", "Economy"),
        TerminologyGlossaryEntry("seed_hi_8", "Gross Domestic Product", "सकल घरेलू उत्पाद", "hi", "Economy"),
        TerminologyGlossaryEntry("seed_hi_9", "Inflation", "मुद्रास्फीति", "hi", "Economy"),
        TerminologyGlossaryEntry("seed_hi_10", "Supreme Court", "सर्वोच्च न्यायालय", "hi", "Polity")
    )

    private val _glossaryEntries = MutableStateFlow<List<TerminologyGlossaryEntry>>(defaultSeedGlossary)
    val glossaryEntries: StateFlow<List<TerminologyGlossaryEntry>> = _glossaryEntries.asStateFlow()

    private val _memoryEntries = MutableStateFlow<List<TranslationMemoryEntry>>(emptyList())
    val memoryEntries: StateFlow<List<TranslationMemoryEntry>> = _memoryEntries.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val glossaryJson = prefs.getString(KEY_GLOSSARY, null)
        if (!glossaryJson.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<List<TerminologyGlossaryEntry>>() {}.type
                val parsed: List<TerminologyGlossaryEntry>? = gson.fromJson(glossaryJson, type)
                if (!parsed.isNullOrEmpty()) {
                    _glossaryEntries.value = parsed.filterNot { LanguagePolicyEngine.isRemovedLegacyLanguage(it.targetLanguageCode) }
                }
            }
        }
        val memJson = prefs.getString(KEY_MEMORY, null)
        if (!memJson.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<List<TranslationMemoryEntry>>() {}.type
                val parsed: List<TranslationMemoryEntry>? = gson.fromJson(memJson, type)
                if (parsed != null) {
                    _memoryEntries.value = parsed.filterNot { LanguagePolicyEngine.isRemovedLegacyLanguage(it.targetLang) }
                }
            }
        }
    }

    fun clearForTesting(keepSeeds: Boolean = true) {
        _glossaryEntries.value = if (keepSeeds) defaultSeedGlossary else emptyList()
        _memoryEntries.value = emptyList()
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    private fun persistGlossary() {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit().putString(KEY_GLOSSARY, gson.toJson(_glossaryEntries.value)).apply()
    }

    private fun persistMemory() {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit().putString(KEY_MEMORY, gson.toJson(_memoryEntries.value)).apply()
    }

    // =========================================================================
    // TERMINOLOGY DICTIONARY (GLOSSARY)
    // =========================================================================

    fun upsertGlossaryEntry(entry: TerminologyGlossaryEntry): TerminologyGlossaryEntry? {
        val lang = normalizeTranslationLanguageCode(entry.targetLanguageCode)
        if (lang == "en" || LanguagePolicyEngine.isRemovedLegacyLanguage(lang)) return null
        if (entry.sourceTerm.isBlank() || entry.targetTerm.isBlank()) return null

        val clean = entry.copy(
            sourceTerm = entry.sourceTerm.trim(),
            targetTerm = entry.targetTerm.trim(),
            targetLanguageCode = lang,
            subjectScope = entry.subjectScope.trim(),
            examAppId = entry.examAppId.trim(),
            updatedAt = System.currentTimeMillis()
        )
        val current = _glossaryEntries.value.toMutableList()
        val idx = current.indexOfFirst {
            it.id == clean.id || (
                it.sourceTerm.equals(clean.sourceTerm, ignoreCase = true) &&
                    it.targetLanguageCode == clean.targetLanguageCode &&
                    it.subjectScope.equals(clean.subjectScope, ignoreCase = true) &&
                    it.examAppId.equals(clean.examAppId, ignoreCase = true)
                )
        }
        if (idx >= 0) current[idx] = clean else current.add(0, clean)
        _glossaryEntries.value = current
        persistGlossary()
        return clean
    }

    fun deleteGlossaryEntry(id: String): Boolean {
        val current = _glossaryEntries.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        _glossaryEntries.value = updated
        persistGlossary()
        return true
    }

    fun toggleGlossaryActive(id: String, active: Boolean) {
        _glossaryEntries.value = _glossaryEntries.value.map {
            if (it.id == id) it.copy(isActive = active, updatedAt = System.currentTimeMillis()) else it
        }
        persistGlossary()
    }

    fun findMatchingGlossaryEntries(
        sourceText: String,
        targetLanguageCode: String,
        subjectScope: String = "",
        examAppId: String = ""
    ): List<TerminologyGlossaryEntry> {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (sourceText.isBlank() || normLang == "en" || LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) {
            return emptyList()
        }
        val cleanScope = subjectScope.trim().lowercase(Locale.ROOT)
        val cleanApp = examAppId.trim().lowercase(Locale.ROOT)
        return _glossaryEntries.value.filter { entry ->
            if (!entry.isActive) return@filter false
            if (normalizeTranslationLanguageCode(entry.targetLanguageCode) != normLang) return@filter false
            val appMatches = entry.examAppId.isBlank() || cleanApp.isBlank() ||
                entry.examAppId.trim().lowercase(Locale.ROOT) == cleanApp
            val scopeMatches = entry.subjectScope.isBlank() || cleanScope.isBlank() ||
                cleanScope.contains(entry.subjectScope.trim().lowercase(Locale.ROOT)) ||
                entry.subjectScope.trim().lowercase(Locale.ROOT).contains(cleanScope)
            if (!appMatches || !scopeMatches) return@filter false

            val pattern = Regex("\\b${Regex.escape(entry.sourceTerm)}\\b", RegexOption.IGNORE_CASE)
            pattern.containsMatchIn(sourceText)
        }.sortedWith(
            compareByDescending<TerminologyGlossaryEntry> { it.examAppId.isNotBlank() }
                .thenByDescending { it.subjectScope.isNotBlank() }
                .thenByDescending { it.sourceTerm.length }
        )
    }

    /**
     * If remote/machine translation leaves a glossary English phrase untranslated or
     * if exact whole-phrase terminology exists, replaces leftover English term occurrences
     * with the approved glossary equivalent while leaving technical symbols intact.
     */
    fun applyGlossaryEnforcement(
        sourceText: String,
        translatedText: String,
        targetLanguageCode: String,
        subjectScope: String = "",
        examAppId: String = ""
    ): String {
        val matches = findMatchingGlossaryEntries(sourceText, targetLanguageCode, subjectScope, examAppId)
        if (matches.isEmpty() || translatedText.isBlank()) return translatedText
        var result = translatedText
        for (entry in matches) {
            val regex = Regex("\\b${Regex.escape(entry.sourceTerm)}\\b", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(result)) {
                result = regex.replace(result, Regex.escapeReplacement(entry.targetTerm))
            }
        }
        return result
    }

    // =========================================================================
    // TRANSLATION MEMORY (TM)
    // =========================================================================

    fun normalizeSegmentForMemory(text: String): String {
        return text.trim()
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.ROOT)
    }

    fun computeSegmentHash(normalizedText: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(normalizedText.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun buildMemoryKey(hash: String, targetLang: String, scopeKey: String): String {
        val normScope = scopeKey.trim().lowercase(Locale.ROOT).ifBlank { "global" }
        return "${hash}_${normalizeTranslationLanguageCode(targetLang)}_$normScope"
    }

    fun lookupMemory(
        sourceText: String,
        targetLanguageCode: String,
        scopeKey: String = ""
    ): TranslationMemoryEntry? {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (sourceText.isBlank() || normLang == "en" || LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) {
            return null
        }
        val normSource = normalizeSegmentForMemory(sourceText)
        val hash = computeSegmentHash(normSource)
        val cleanScope = scopeKey.trim().lowercase(Locale.ROOT)

        val candidates = _memoryEntries.value.filter {
            it.normalizedSourceHash == hash && normalizeTranslationLanguageCode(it.targetLang) == normLang
        }
        if (candidates.isEmpty()) return null

        val best = candidates.sortedWith(
            compareByDescending<TranslationMemoryEntry> {
                cleanScope.isNotBlank() && it.scopeKey.equals(cleanScope, ignoreCase = true)
            }
                .thenByDescending { it.isAdminApproved }
                .thenByDescending { it.hitCount }
                .thenByDescending { it.updatedAt }
        ).firstOrNull()

        if (best != null) {
            _memoryEntries.value = _memoryEntries.value.map {
                if (it.key == best.key) it.copy(hitCount = it.hitCount + 1) else it
            }
        }
        return best
    }

    fun recordMemory(
        sourceText: String,
        translatedText: String,
        targetLanguageCode: String,
        scopeKey: String = "",
        isAdminApproved: Boolean = false
    ): TranslationMemoryEntry? {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (sourceText.isBlank() || translatedText.isBlank() || normLang == "en") return null
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) return null
        if (sourceText.trim().equals(translatedText.trim(), ignoreCase = true) && sourceText.length > 6) {
            return null
        }
        val normSource = normalizeSegmentForMemory(sourceText)
        val hash = computeSegmentHash(normSource)
        val cleanScope = scopeKey.trim().lowercase(Locale.ROOT).ifBlank { "global" }
        val key = buildMemoryKey(hash, normLang, cleanScope)

        val current = _memoryEntries.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.key == key }
        val updated = if (existingIdx >= 0) {
            val prev = current[existingIdx]
            prev.copy(
                translatedText = translatedText.trim(),
                isAdminApproved = prev.isAdminApproved || isAdminApproved,
                hitCount = prev.hitCount + 1,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            TranslationMemoryEntry(
                key = key,
                normalizedSourceHash = hash,
                sourceText = sourceText.trim(),
                translatedText = translatedText.trim(),
                sourceLang = "en",
                targetLang = normLang,
                scopeKey = cleanScope,
                isAdminApproved = isAdminApproved,
                hitCount = 1,
                updatedAt = System.currentTimeMillis()
            )
        }
        if (existingIdx >= 0) current[existingIdx] = updated else current.add(0, updated)
        if (current.size > MAX_MEMORY_ENTRIES) {
            _memoryEntries.value = current
                .sortedWith(compareByDescending<TranslationMemoryEntry> { it.isAdminApproved }.thenByDescending { it.updatedAt })
                .take(MAX_MEMORY_ENTRIES)
        } else {
            _memoryEntries.value = current
        }
        persistMemory()
        return updated
    }

    fun deleteMemoryEntry(key: String) {
        _memoryEntries.value = _memoryEntries.value.filterNot { it.key == key }
        persistMemory()
    }
}
