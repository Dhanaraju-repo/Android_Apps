package com.example.util

import android.content.Context
import com.example.model.ExamType
import com.example.model.LocalizedQuestionContent
import com.example.model.MigrationAuditEntry
import com.example.model.MigrationAuditReport
import com.example.model.MigrationBackupSnapshot
import com.example.model.MigrationExamGroup
import com.example.model.MigrationLegacyAppRecord
import com.example.model.Question
import com.example.model.SupportedLanguageCatalog
import com.example.model.UnifiedExamConfig
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class QuestionConsolidationOutcome(
    val consolidatedQuestions: List<Question>,
    val mergedCount: Int,
    val preservedDistinctCount: Int,
    val duplicateCount: Int
)

/**
 * Non-destructive Exam & MCQ Consolidation Engine.
 *
 * Safety guarantees:
 * 1. Never assumes matches from loose display names; pairs strictly via verified
 *    canonical base ID AND canonical package prefix + language suffix.
 * 2. Never deletes legacy records automatically (legacyRecordsDeleted == 0).
 * 3. Always creates a timestamped Backup Snapshot prior to applying migration.
 * 4. Produces a complete Migration Audit Report (exportable as JSON).
 * 5. Supports 1-click Rollback to any saved Backup Snapshot.
 */
object ExamConsolidationMigrationEngine {

    private const val PREFS_NAME = "multilingual_migration_engine_v1"
    private const val KEY_BACKUPS = "migration_backups_json"
    private const val KEY_LAST_REPORT = "migration_last_audit_report_json"

    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val _backups = MutableStateFlow<List<MigrationBackupSnapshot>>(emptyList())
    val backups: StateFlow<List<MigrationBackupSnapshot>> = _backups.asStateFlow()

    private val _lastReport = MutableStateFlow<MigrationAuditReport?>(null)
    val lastReport: StateFlow<MigrationAuditReport?> = _lastReport.asStateFlow()

    fun loadPersistedState(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_BACKUPS, null)?.let { json ->
            try {
                val type = object : TypeToken<List<MigrationBackupSnapshot>>() {}.type
                val parsed: List<MigrationBackupSnapshot>? = gson.fromJson(json, type)
                if (parsed != null) _backups.value = parsed
            } catch (_: Exception) {}
        }
        prefs.getString(KEY_LAST_REPORT, null)?.let { json ->
            try {
                _lastReport.value = gson.fromJson(json, MigrationAuditReport::class.java)
            } catch (_: Exception) {}
        }
    }

    /**
     * Reads legacy medium-split entries directly from assets/apps_config.json.
     */
    fun loadLegacyAppsFromAssets(context: Context): List<MigrationLegacyAppRecord> {
        return try {
            val raw = context.assets.open("apps_config.json").bufferedReader().use { it.readText() }
            parseLegacyAppsJson(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseLegacyAppsJson(rawJson: String): List<MigrationLegacyAppRecord> {
        val records = mutableListOf<MigrationLegacyAppRecord>()
        val array = JsonParser.parseString(rawJson).asJsonArray
        array.forEach { elem ->
            if (elem.isJsonObject) {
                val o = elem.asJsonObject
                records.add(
                    MigrationLegacyAppRecord(
                        id = o.get("id")?.asString.orEmpty(),
                        name = o.get("name")?.asString.orEmpty(),
                        medium = o.get("medium")?.asString.orEmpty(),
                        languageCode = o.get("languageCode")?.asString.orEmpty().lowercase(Locale.ROOT),
                        packageName = o.get("package")?.asString.orEmpty()
                    )
                )
            }
        }
        return records
    }

    /**
     * Safely inspects legacy apps and groups verified pairs sharing the EXACT same
     * canonical base ID and canonical package prefix. Never fuzzy-matches by name alone.
     */
    fun analyzeLegacyApps(records: List<MigrationLegacyAppRecord>): List<MigrationExamGroup> {
        val groupedByCanonicalKey = LinkedHashMap<String, MutableList<MigrationLegacyAppRecord>>()
        val ambiguousGroups = mutableListOf<MigrationExamGroup>()

        records.forEach { record ->
            val lang = record.languageCode.trim().lowercase(Locale.ROOT)
            val idMatchesLangSuffix = lang.isNotBlank() &&
                SupportedLanguageCatalog.isKnownCode(lang) &&
                record.id.lowercase(Locale.ROOT).endsWith("-$lang")
            val pkgMatchesLangSuffix = lang.isNotBlank() &&
                record.packageName.lowercase(Locale.ROOT).endsWith(".$lang")

            if (!idMatchesLangSuffix || !pkgMatchesLangSuffix) {
                ambiguousGroups.add(
                    MigrationExamGroup(
                        unifiedExamId = record.id.uppercase(Locale.ROOT).replace("-", "_"),
                        unifiedDisplayName = cleanUnifiedDisplayName(record.name),
                        examType = inferExamType(record.id, record.packageName),
                        stateOrCategory = inferRegionLabel(record.id),
                        packageBase = record.packageName,
                        supportedLanguages = listOf(lang.ifBlank { "en" }),
                        legacyRecords = listOf(record),
                        confidenceNote = "Skipped auto-pair: ID/package suffix does not strictly verify language '$lang'.",
                        isSafeToMerge = false
                    )
                )
            } else {
                val baseId = record.id.substring(0, record.id.length - lang.length - 1)
                val pkgBase = record.packageName.substring(0, record.packageName.length - lang.length - 1)
                val canonicalKey = "$baseId||$pkgBase"
                groupedByCanonicalKey.getOrPut(canonicalKey) { mutableListOf() }.add(record)
            }
        }

        val safeGroups = groupedByCanonicalKey.map { (canonicalKey, groupRecords) ->
            val parts = canonicalKey.split("||")
            val baseId = parts[0]
            val pkgBase = parts[1]
            val distinctLangs = groupRecords.map { it.languageCode.lowercase(Locale.ROOT) }.distinct()
            // Order mother language first, English second (consistent with UX spec)
            val orderedLangs = distinctLangs.sortedWith(compareBy<String> { it == "en" }.thenBy { it })
            val primaryDisplayName = cleanUnifiedDisplayName(
                groupRecords.firstOrNull { it.languageCode == "en" }?.name ?: groupRecords.first().name
            )
            val unifiedId = baseId.uppercase(Locale.ROOT).replace("-", "_")
            val isPair = orderedLangs.size == 2 && "en" in orderedLangs
            val note = when {
                isPair -> "Verified exact canonical ID & package prefix match (${orderedLangs.joinToString(" + ")})."
                orderedLangs.size == 1 -> "Single verified language legacy app; preserved without unsafe guessing."
                else -> "Multiple languages (${orderedLangs.joinToString(", ")}) share canonical base; requires review before 2-language cap."
            }
            MigrationExamGroup(
                unifiedExamId = unifiedId,
                unifiedDisplayName = primaryDisplayName,
                examType = inferExamType(baseId, pkgBase),
                stateOrCategory = inferRegionLabel(baseId),
                packageBase = pkgBase,
                supportedLanguages = orderedLangs.take(2),
                legacyRecords = groupRecords,
                confidenceNote = note,
                isSafeToMerge = orderedLangs.size <= 2
            )
        }

        return safeGroups + ambiguousGroups
    }

    /**
     * Merges MCQs across paired legacy apps without deleting source records.
     * Matches strictly by shared base question ID or identical canonical subject+topic+set+order key,
     * preserving language-specific explanations and flagging exact duplicates.
     */
    fun consolidateQuestionsForGroup(
        group: MigrationExamGroup,
        allQuestions: List<Question>
    ): QuestionConsolidationOutcome {
        val legacyIds = group.legacyRecords.map { it.id.lowercase(Locale.ROOT) }.toSet()
        val langByLegacyAppId = group.legacyRecords.associate { it.id.lowercase(Locale.ROOT) to it.languageCode.lowercase(Locale.ROOT) }
        val groupQuestions = allQuestions.filter { q ->
            q.appId.lowercase(Locale.ROOT) in legacyIds || q.appId.equals(group.unifiedExamId, ignoreCase = true)
        }
        if (groupQuestions.isEmpty()) {
            return QuestionConsolidationOutcome(emptyList(), 0, 0, 0)
        }

        val mergedByKey = LinkedHashMap<String, Question>()
        val seenTextHashes = HashSet<String>()
        var mergedCount = 0
        var duplicateCount = 0

        groupQuestions.forEach { q ->
            val inferredLang = langByLegacyAppId[q.appId.lowercase(Locale.ROOT)]
                ?: q.languages.keys.firstOrNull()
                ?: "en"

            // Strip any language suffix from legacy question IDs (e.g., SSC_MTS_001_HI -> SSC_MTS_001)
            val canonicalQId = stripQuestionLangSuffix(q.id, inferredLang)
            val normalizedText = MultilingualExamManager.normalizeForDuplicateCheck(q.questionText)
            val textHashKey = "$inferredLang::$normalizedText"

            val incomingLanguages = q.languages.ifEmpty {
                mapOf(
                    inferredLang to LocalizedQuestionContent(
                        question = q.questionText,
                        options = q.options,
                        explanation = q.explanation.orEmpty(),
                        isVerified = q.isVerified,
                        updatedAt = q.updatedAt
                    )
                )
            }

            val existing = mergedByKey[canonicalQId]
            if (existing != null) {
                val mergedLangs = existing.languages.toMutableMap()
                var addedNewLang = false
                incomingLanguages.forEach { (code, content) ->
                    val alreadyHas = mergedLangs[code]
                    if (alreadyHas == null) {
                        mergedLangs[code] = content
                        addedNewLang = true
                    } else if (MultilingualExamManager.normalizeForDuplicateCheck(alreadyHas.question) ==
                        MultilingualExamManager.normalizeForDuplicateCheck(content.question)
                    ) {
                        duplicateCount++
                    }
                }
                if (addedNewLang) {
                    mergedCount++
                }
                val primaryEn = mergedLangs["en"] ?: mergedLangs.values.firstOrNull()
                mergedByKey[canonicalQId] = existing.copy(
                    appId = group.unifiedExamId,
                    questionText = primaryEn?.question ?: existing.questionText,
                    options = primaryEn?.options ?: existing.options,
                    explanation = primaryEn?.explanation ?: existing.explanation,
                    languages = mergedLangs,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                if (normalizedText.isNotBlank() && !seenTextHashes.add(textHashKey)) {
                    duplicateCount++
                } else {
                    val primaryEn = incomingLanguages["en"] ?: incomingLanguages.values.firstOrNull()
                    mergedByKey[canonicalQId] = q.copy(
                        id = canonicalQId,
                        appId = group.unifiedExamId,
                        questionText = primaryEn?.question ?: q.questionText,
                        options = primaryEn?.options ?: q.options,
                        explanation = primaryEn?.explanation ?: q.explanation,
                        languages = incomingLanguages
                    )
                }
            }
        }

        val consolidated = mergedByKey.values.toList()
        val preservedDistinct = (consolidated.size - mergedCount).coerceAtLeast(0)
        return QuestionConsolidationOutcome(
            consolidatedQuestions = consolidated,
            mergedCount = mergedCount,
            preservedDistinctCount = preservedDistinct,
            duplicateCount = duplicateCount
        )
    }

    /**
     * Executes non-destructive consolidation with mandatory Backup Snapshot,
     * generating unified exams, consolidated MCQs, and a full Audit Report.
     */
    fun executeSafeConsolidation(
        context: Context?,
        legacyRecords: List<MigrationLegacyAppRecord>,
        currentQuestions: List<Question>,
        applyToRuntimeState: Boolean = true,
        onConsolidatedQuestionsReady: (List<Question>) -> Unit = {}
    ): Pair<MigrationAuditReport, List<UnifiedExamConfig>> {
        val now = System.currentTimeMillis()
        val backupId = "backup_$now"

        // Step 1: Create mandatory Backup Snapshot before changing any state
        val snapshot = MigrationBackupSnapshot(
            backupId = backupId,
            createdAt = now,
            label = "Pre-Consolidation Backup (${legacyRecords.size} legacy apps)",
            previousUnifiedExamsJson = gson.toJson(MultilingualExamManager.unifiedExams.value),
            previousQuestionsJson = gson.toJson(currentQuestions),
            examCount = MultilingualExamManager.unifiedExams.value.size,
            questionCount = currentQuestions.size
        )
        val updatedBackups = (listOf(snapshot) + _backups.value).take(10)
        _backups.value = updatedBackups
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_BACKUPS, gson.toJson(updatedBackups))
            ?.apply()

        // Step 2: Analyze & consolidate safely
        val groups = analyzeLegacyApps(legacyRecords)
        val auditEntries = mutableListOf<MigrationAuditEntry>()
        val generatedExams = mutableListOf<UnifiedExamConfig>()
        val allConsolidatedQuestions = mutableListOf<Question>()

        var pairsConsolidated = 0
        var skippedAmbiguous = 0
        var totalMergedQuestions = 0
        var totalDuplicatesFlagged = 0

        val accentPalette = listOf(
            0xFF2563EB to 0xFF1D4ED8,
            0xFF059669 to 0xFF047857,
            0xFF4F46E5 to 0xFF4338CA,
            0xFFD97706 to 0xFFB45309,
            0xFF0D9488 to 0xFF0F766E,
            0xFF7C3AED to 0xFF6D28D9
        )

        groups.forEachIndexed { idx, group ->
            if (!group.isSafeToMerge) {
                skippedAmbiguous++
                auditEntries.add(
                    MigrationAuditEntry(
                        unifiedExamId = group.unifiedExamId,
                        unifiedExamName = group.unifiedDisplayName,
                        sourceLegacyAppIds = group.legacyRecords.map { it.id },
                        mergedLanguages = group.supportedLanguages,
                        mergedQuestionCount = 0,
                        preservedDistinctQuestionCount = 0,
                        duplicateQuestionCount = 0,
                        status = "SKIPPED_AMBIGUOUS",
                        notes = group.confidenceNote
                    )
                )
            } else {
                val (accent, secondary) = accentPalette[idx % accentPalette.size]
                val unifiedConfig = UnifiedExamConfig(
                    examId = group.unifiedExamId,
                    name = group.unifiedDisplayName,
                    shortName = group.unifiedDisplayName.take(14),
                    category = group.stateOrCategory,
                    examType = group.examType,
                    stateName = if (group.examType == ExamType.STATE) group.stateOrCategory else "",
                    supportedLanguages = group.supportedLanguages,
                    defaultLanguage = group.supportedLanguages.firstOrNull() ?: "en",
                    accentColorHex = accent,
                    secondaryAccentHex = secondary,
                    isPublished = true,
                    isVisible = true,
                    legacyAppIds = group.legacyRecords.map { it.id },
                    packageBase = group.packageBase,
                    description = "Consolidated ${group.unifiedDisplayName} supporting ${
                        group.supportedLanguages.joinToString(" + ") { SupportedLanguageCatalog.findByCode(it).englishName }
                    }.",
                    updatedAt = now
                )
                generatedExams.add(unifiedConfig)

                val qOutcome = consolidateQuestionsForGroup(group, currentQuestions)
                allConsolidatedQuestions.addAll(qOutcome.consolidatedQuestions)
                totalMergedQuestions += qOutcome.mergedCount
                totalDuplicatesFlagged += qOutcome.duplicateCount

                val isPair = group.legacyRecords.size >= 2
                if (isPair) pairsConsolidated++

                auditEntries.add(
                    MigrationAuditEntry(
                        unifiedExamId = unifiedConfig.examId,
                        unifiedExamName = unifiedConfig.name,
                        sourceLegacyAppIds = unifiedConfig.legacyAppIds,
                        mergedLanguages = unifiedConfig.supportedLanguages,
                        mergedQuestionCount = qOutcome.mergedCount,
                        preservedDistinctQuestionCount = qOutcome.preservedDistinctCount,
                        duplicateQuestionCount = qOutcome.duplicateCount,
                        status = if (isPair) "MERGED" else "SINGLE_LANGUAGE_PRESERVED",
                        notes = group.confidenceNote
                    )
                )
            }
        }

        val report = MigrationAuditReport(
            reportId = "audit_$now",
            backupId = backupId,
            executedAt = now,
            totalLegacyAppsScanned = legacyRecords.size,
            totalUnifiedExamsGenerated = generatedExams.size,
            totalPairsConsolidated = pairsConsolidated,
            totalSkippedAmbiguous = skippedAmbiguous,
            totalQuestionsMerged = totalMergedQuestions,
            totalDuplicatesFlagged = totalDuplicatesFlagged,
            legacyRecordsDeleted = 0, // Strictly non-destructive
            entries = auditEntries
        )

        _lastReport.value = report
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_LAST_REPORT, gson.toJson(report))
            ?.apply()

        if (applyToRuntimeState && generatedExams.isNotEmpty()) {
            // Merge generated unified exams into catalog without deleting existing configured exams
            val existingById = MultilingualExamManager.unifiedExams.value
                .associateBy { it.examId.uppercase(Locale.ROOT) }
                .toMutableMap()
            generatedExams.forEach { generated ->
                val prev = existingById[generated.examId.uppercase(Locale.ROOT)]
                existingById[generated.examId.uppercase(Locale.ROOT)] = if (prev != null) {
                    prev.copy(
                        legacyAppIds = (prev.legacyAppIds + generated.legacyAppIds).distinct(),
                        packageBase = generated.packageBase.ifBlank { prev.packageBase },
                        updatedAt = now
                    )
                } else {
                    generated
                }
            }
            MultilingualExamManager.replaceUnifiedExams(context, existingById.values.toList())
            if (allConsolidatedQuestions.isNotEmpty()) {
                onConsolidatedQuestionsReady(allConsolidatedQuestions)
            }
        }

        return report to generatedExams
    }

    /**
     * 1-click Rollback restoring pre-migration Unified Exams and Questions from Backup Snapshot.
     */
    fun rollbackToBackup(
        context: Context?,
        backupId: String,
        onRestoreQuestions: (List<Question>) -> Unit = {}
    ): Boolean {
        val snapshot = _backups.value.firstOrNull { it.backupId == backupId } ?: return false
        return try {
            val examsType = object : TypeToken<List<UnifiedExamConfig>>() {}.type
            val restoredExams: List<UnifiedExamConfig> = gson.fromJson(snapshot.previousUnifiedExamsJson, examsType)
            val questionsType = object : TypeToken<List<Question>>() {}.type
            val restoredQuestions: List<Question> = gson.fromJson(snapshot.previousQuestionsJson, questionsType)

            MultilingualExamManager.replaceUnifiedExams(context, restoredExams)
            onRestoreQuestions(restoredQuestions)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportAuditReportJson(report: MigrationAuditReport): String = gson.toJson(report)

    private fun cleanUnifiedDisplayName(rawName: String): String {
        return rawName
            .replace(Regex("\\s*\\((English|Telugu|Hindi|Tamil|Kannada|Malayalam|Marathi|Bengali|Odia|Gujarati|Assamese|Punjabi)\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(English|Telugu|Hindi|Tamil|Kannada|Malayalam|Marathi|Bengali|Odia|Gujarati|Assamese|Punjabi)$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun stripQuestionLangSuffix(questionId: String, langCode: String): String {
        val clean = questionId.trim()
        val suffixUnderscore = "_${langCode.uppercase(Locale.ROOT)}"
        val suffixDash = "-${langCode.lowercase(Locale.ROOT)}"
        return when {
            clean.uppercase(Locale.ROOT).endsWith(suffixUnderscore) -> clean.dropLast(suffixUnderscore.length)
            clean.lowercase(Locale.ROOT).endsWith(suffixDash) -> clean.dropLast(suffixDash.length)
            else -> clean
        }
    }

    private fun inferExamType(baseId: String, pkgBase: String): ExamType {
        val s = "$baseId $pkgBase".lowercase(Locale.ROOT)
        val centralKeywords = listOf("central", "ssc", "rrb", "upsc", "ibps", "sbi", "banking", "nda", "cds", "ctet", "railway")
        return if (centralKeywords.any { s.contains(it) }) ExamType.CENTRAL else ExamType.STATE
    }

    private fun inferRegionLabel(baseId: String): String {
        val lower = baseId.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("andhra-pradesh") -> "Andhra Pradesh"
            lower.startsWith("telangana") -> "Telangana"
            lower.startsWith("tamil-nadu") -> "Tamil Nadu"
            lower.startsWith("karnataka") -> "Karnataka"
            lower.startsWith("kerala") -> "Kerala"
            lower.startsWith("maharashtra") -> "Maharashtra"
            lower.startsWith("west-bengal") -> "West Bengal"
            lower.startsWith("odisha") -> "Odisha"
            lower.startsWith("gujarat") -> "Gujarat"
            lower.startsWith("assam") -> "Assam"
            lower.startsWith("uttar-pradesh") -> "Uttar Pradesh"
            lower.startsWith("bihar") -> "Bihar"
            lower.startsWith("rajasthan") -> "Rajasthan"
            lower.startsWith("madhya-pradesh") -> "Madhya Pradesh"
            lower.startsWith("chhattisgarh") -> "Chhattisgarh"
            lower.startsWith("haryana") -> "Haryana"
            lower.startsWith("punjab") -> "Punjab"
            else -> "Central Government"
        }
    }
}
