package com.example.ui.screens

import android.widget.Toast
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguage
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import com.example.ui.components.AppFhdImage
import com.example.util.MultilingualExamManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONException
import org.json.JSONObject

sealed class UrlReviewTarget {
    data class WebUrl(val model: WebUrlContentModel, val isUniversalCa: Boolean) : UrlReviewTarget()
    data class ExternalCa(val article: CurrentAffair) : UrlReviewTarget()
}

private enum class UrlRichTextAction {
    HEADING,
    BOLD,
    ITALIC,
    LINK,
    IMAGE,
    TABLE,
    BULLET_LIST,
    NUMBERED_LIST
}

@Composable
private fun UrlRichTextToolbar(onAction: (UrlRichTextAction) -> Unit) {
    val actions = listOf(
        UrlRichTextAction.HEADING to "H2",
        UrlRichTextAction.BOLD to "B",
        UrlRichTextAction.ITALIC to "I",
        UrlRichTextAction.LINK to "Link",
        UrlRichTextAction.IMAGE to "Image",
        UrlRichTextAction.TABLE to "Table",
        UrlRichTextAction.BULLET_LIST to "• List",
        UrlRichTextAction.NUMBERED_LIST to "1. List"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        actions.forEach { (action, label) ->
            Surface(
                onClick = { onAction(action) },
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier.heightIn(min = 40.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155)
                    )
                }
            }
        }
    }
}

private fun applyUrlRichTextAction(
    value: TextFieldValue,
    action: UrlRichTextAction,
    url: String = ""
): TextFieldValue {
    val text = value.text
    val start = value.selection.start.coerceIn(0, text.length)
    val end = value.selection.end.coerceIn(0, text.length)
    val selectionStart = minOf(start, end)
    val selectionEnd = maxOf(start, end)
    val selectedText = text.substring(selectionStart, selectionEnd)

    fun replace(replacement: String, caretOffset: Int): TextFieldValue {
        val nextText = text.replaceRange(selectionStart, selectionEnd, replacement)
        return TextFieldValue(
            text = nextText,
            selection = TextRange(selectionStart + caretOffset)
        )
    }

    return when (action) {
        UrlRichTextAction.HEADING -> {
            val lineStart = text.lastIndexOf('\n', (selectionStart - 1).coerceAtLeast(0)).let {
                if (it < 0) 0 else it + 1
            }
            val prefix = "## "
            val nextText = text.replaceRange(lineStart, lineStart, prefix)
            TextFieldValue(nextText, TextRange(selectionStart + prefix.length))
        }
        UrlRichTextAction.BOLD -> {
            val replacement = "**${selectedText.ifBlank { "bold text" }}**"
            replace(replacement, if (selectedText.isBlank()) 2 else replacement.length)
        }
        UrlRichTextAction.ITALIC -> {
            val replacement = "*${selectedText.ifBlank { "italic text" }}*"
            replace(replacement, if (selectedText.isBlank()) 1 else replacement.length)
        }
        UrlRichTextAction.LINK -> {
            val label = selectedText.ifBlank { "link text" }
            val replacement = "[$label](${url.ifBlank { "https://example.com" }})"
            replace(replacement, replacement.length)
        }
        UrlRichTextAction.IMAGE -> {
            val alt = selectedText.ifBlank { "image alt text" }
            val replacement = "![$alt](${url.ifBlank { "https://app-cdn.learning-academy.in/image.jpg" }})"
            replace(replacement, replacement.length)
        }
        UrlRichTextAction.TABLE -> {
            val table = "| Column 1 | Column 2 |\n| --- | --- |\n| Cell | Cell |"
            val separator = if (selectionStart > 0 && text[selectionStart - 1] != '\n') "\n" else ""
            replace("$separator$table\n", "$separator$table\n".length)
        }
        UrlRichTextAction.BULLET_LIST -> {
            val lineStart = text.lastIndexOf('\n', (selectionStart - 1).coerceAtLeast(0)).let {
                if (it < 0) 0 else it + 1
            }
            val lineEnd = text.indexOf('\n', selectionEnd.coerceAtMost(text.length)).let {
                if (it < 0) text.length else it
            }
            val block = text.substring(lineStart, lineEnd)
            val replacement = block.lines().joinToString("\n") { line ->
                if (line.isBlank()) line else "• $line"
            }
            val nextText = text.replaceRange(lineStart, lineEnd, replacement)
            TextFieldValue(nextText, TextRange(lineStart + replacement.length))
        }
        UrlRichTextAction.NUMBERED_LIST -> {
            val lineStart = text.lastIndexOf('\n', (selectionStart - 1).coerceAtLeast(0)).let {
                if (it < 0) 0 else it + 1
            }
            val lineEnd = text.indexOf('\n', selectionEnd.coerceAtMost(text.length)).let {
                if (it < 0) text.length else it
            }
            val block = text.substring(lineStart, lineEnd)
            val replacement = block.lines().mapIndexed { index, line ->
                if (line.isBlank()) line else "${index + 1}. $line"
            }.joinToString("\n")
            val nextText = text.replaceRange(lineStart, lineEnd, replacement)
            TextFieldValue(nextText, TextRange(lineStart + replacement.length))
        }
    }
}

@Composable
fun AdminUrlArticleTranslationDialog(
    initialTarget: UrlReviewTarget,
    onDismiss: () -> Unit,
    onUpdated: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember(initialTarget) { mutableStateOf(initialTarget) }

    val targetAppId = remember(target) {
        when (val t = target) {
            is UrlReviewTarget.WebUrl -> {
                if (t.model.appId.equals("ALL", ignoreCase = true) || t.model.appId.isBlank()) {
                    SampleData.currentActiveAppId.value
                } else {
                    t.model.appId
                }
            }
            is UrlReviewTarget.ExternalCa -> t.article.appId.ifBlank { SampleData.currentActiveAppId.value }
        }
    }

    val languages = remember(targetAppId) {
        MultilingualExamManager.getReaderLanguagesForExam(targetAppId, respectStudentVisibility = false)
            .ifEmpty {
                com.example.util.LanguagePolicyEngine.resolveLanguagesForExam(targetAppId)
            }
    }

    var dialogMode by remember { mutableIntStateOf(0) } // 0 = Preview, 1 = Edit & Verify, 2 = Visibility
    var activeLangCode by remember(languages) {
        mutableStateOf(languages.getOrNull(1)?.code ?: "en")
    }
    var isFetching by remember { mutableStateOf(false) }
    var isSavingApproval by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var rejectionNoteInput by remember { mutableStateOf("") }

    fun readFieldsForLang(t: UrlReviewTarget, code: String): Triple<String, String, String> = when (t) {
        is UrlReviewTarget.WebUrl -> Triple(
            t.model.resolveLocalizedTitle(code, enforceApproval = false),
            t.model.resolveLocalizedSummary(code, enforceApproval = false),
            t.model.resolveLocalizedContent(code, enforceApproval = false)
        )
        is UrlReviewTarget.ExternalCa -> Triple(
            t.article.resolveLocalizedTitle(code, enforceApproval = false),
            t.article.resolveLocalizedSummary(code, enforceApproval = false),
            t.article.resolveLocalizedContent(code, enforceApproval = false)
        )
    }

    fun readStatusForLang(t: UrlReviewTarget, code: String): TranslationWorkflowStatus = when (t) {
        is UrlReviewTarget.WebUrl -> t.model.resolvedTranslationStatus(code)
        is UrlReviewTarget.ExternalCa -> t.article.resolvedTranslationStatus(code)
    }

    val (initTitle, initSummary, initBody) = remember(target, activeLangCode) {
        readFieldsForLang(target, activeLangCode)
    }
    var editTitle by remember(target, activeLangCode) { mutableStateOf(initTitle) }
    var editSummary by remember(target, activeLangCode) { mutableStateOf(initSummary) }
    var editContentField by remember(target, activeLangCode) {
        mutableStateOf(TextFieldValue(initBody))
    }
    val editContent = editContentField.text

    val heroImages = remember(target) {
        when (val t = target) {
            is UrlReviewTarget.WebUrl -> (t.model.articleImages as List<String>?).orEmpty()
            is UrlReviewTarget.ExternalCa -> buildList {
                t.article.imageUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
                addAll((t.article.articleImages as List<String>?).orEmpty())
            }.distinct()
        }
    }

    val translationHidden = when (val t = target) {
        is UrlReviewTarget.WebUrl -> t.model.translationHidden
        is UrlReviewTarget.ExternalCa -> t.article.translationHidden
    }
    val hiddenApps = when (val t = target) {
        is UrlReviewTarget.WebUrl -> (t.model.hiddenAppIdsForTranslation as List<String>?).orEmpty()
        is UrlReviewTarget.ExternalCa -> (t.article.hiddenAppIdsForTranslation as List<String>?).orEmpty()
    }
    val sourceUrl = when (val t = target) {
        is UrlReviewTarget.WebUrl -> t.model.normalizedUrl.ifBlank { t.model.url }
        is UrlReviewTarget.ExternalCa -> t.article.externalUrl.ifBlank { t.article.sourceUrl.orEmpty() }
    }
    val itemId = when (val t = target) {
        is UrlReviewTarget.WebUrl -> t.model.id
        is UrlReviewTarget.ExternalCa -> t.article.id
    }
    val itemHistoryType = when (target) {
        is UrlReviewTarget.WebUrl -> com.example.model.TranslationContentType.URL_ARTICLE
        is UrlReviewTarget.ExternalCa -> com.example.model.TranslationContentType.CA_ARTICLE
    }
    var showHistoryDialog by remember(itemId) { mutableStateOf(false) }
    val draftKey = "admin_url_editor_draft_${itemId}_${activeLangCode}"
    val draftPreferences = remember(context) {
        context.getSharedPreferences("admin_url_editor_drafts", android.content.Context.MODE_PRIVATE)
    }
    var draftReadyKey by remember { mutableStateOf("") }
    var draftStatus by remember { mutableStateOf<String?>(null) }
    var pendingRichTextAction by remember { mutableStateOf<UrlRichTextAction?>(null) }
    var richTextUrlInput by remember { mutableStateOf("") }

    LaunchedEffect(draftKey, target) {
        draftReadyKey = ""
        val rawDraft = draftPreferences.getString(draftKey, null)
        if (rawDraft != null) {
            try {
                val draft = JSONObject(rawDraft)
                editTitle = draft.optString("title", initTitle)
                editSummary = draft.optString("summary", initSummary)
                editContentField = TextFieldValue(draft.optString("content", initBody))
                draftStatus = "Recovered unsaved draft"
            } catch (error: JSONException) {
                Log.w("AdminUrlArticleTranslationDialog", "Could not recover URL editor draft", error)
                draftPreferences.edit().remove(draftKey).apply()
                editTitle = initTitle
                editSummary = initSummary
                editContentField = TextFieldValue(initBody)
                draftStatus = "Draft was invalid and was discarded"
            }
        } else {
            editTitle = initTitle
            editSummary = initSummary
            editContentField = TextFieldValue(initBody)
            draftStatus = null
        }
        draftReadyKey = draftKey
    }

    LaunchedEffect(draftKey, draftReadyKey, editTitle, editSummary, editContent, initTitle, initSummary, initBody) {
        if (draftReadyKey != draftKey) return@LaunchedEffect
        val isDirty = editTitle != initTitle || editSummary != initSummary || editContent != initBody
        if (!isDirty) {
            if (draftPreferences.contains(draftKey)) {
                draftPreferences.edit().remove(draftKey).apply()
            }
            if (draftStatus == "Draft autosaved") {
                draftStatus = null
            }
            return@LaunchedEffect
        }
        delay(450)
        val draft = JSONObject()
            .put("title", editTitle)
            .put("summary", editSummary)
            .put("content", editContent)
        draftPreferences.edit().putString(draftKey, draft.toString()).apply()
        draftStatus = "Draft autosaved"
    }

    fun clearDraft() {
        draftPreferences.edit().remove(draftKey).apply()
        draftStatus = "Saved"
    }

    fun saveCurrentEdit() {
        target = when (val t = target) {
            is UrlReviewTarget.WebUrl -> t.copy(
                model = UrlArticleContentEngine.saveManualTranslationEditForWebUrl(
                    context = context,
                    urlModel = t.model,
                    languageCode = activeLangCode,
                    title = editTitle,
                    summary = editSummary,
                    content = editContent,
                    isUniversalCa = t.isUniversalCa
                )
            )
            is UrlReviewTarget.ExternalCa -> t.copy(
                article = UrlArticleContentEngine.saveManualTranslationEditForCurrentAffair(
                    article = t.article,
                    languageCode = activeLangCode,
                    title = editTitle,
                    summary = editSummary,
                    content = editContent
                )
            )
        }
        clearDraft()
        statusBanner = if (activeLangCode == "en") {
            "Saved English content."
        } else {
            "Saved edits as PENDING review. Approve & Publish when verified."
        }
        onUpdated()
    }

    fun verifyCurrentEdit() {
        val (enTitle, enSummary, enBody) = readFieldsForLang(target, "en")
        val check = UrlArticleContentEngine.validateArticleTranslationAccuracy(
            targetLanguageCode = activeLangCode,
            translatedTitle = editTitle,
            translatedSummary = editSummary,
            translatedContent = editContent,
            englishTitle = enTitle,
            englishSummary = enSummary,
            englishContent = enBody
        )
        if (check.isValid) {
            errorBanner = null
            statusBanner = "Accuracy & script check passed for ${SupportedLanguageCatalog.findByCode(activeLangCode).englishName}."
        } else {
            statusBanner = null
            errorBanner = check.errorMessage
        }
    }

    fun approveCurrentEdit() {
        if (isSavingApproval) return
        isSavingApproval = true
        scope.launch {
            val resultPair = try {
                when (val t = target) {
                    is UrlReviewTarget.WebUrl -> {
                        val (saved, check) = UrlArticleContentEngine.verifyAndApproveWebUrlTranslation(
                            context = context,
                            urlModel = t.model,
                            languageCode = activeLangCode,
                            editedTitle = editTitle,
                            editedSummary = editSummary,
                            editedContent = editContent,
                            isUniversalCa = t.isUniversalCa
                        )
                        t.copy(model = saved) to check
                    }
                    is UrlReviewTarget.ExternalCa -> {
                        val (saved, check) = UrlArticleContentEngine.verifyAndApproveCurrentAffairTranslation(
                            article = t.article,
                            languageCode = activeLangCode,
                            editedTitle = editTitle,
                            editedSummary = editSummary,
                            editedContent = editContent
                        )
                        t.copy(article = saved) to check
                    }
                }
            } catch (error: Exception) {
                target to com.example.util.TranslationValidationResult(
                    false,
                    "The approved translation could not be saved: ${error.message ?: "Please retry."}"
                )
            }
            isSavingApproval = false
            target = resultPair.first
            if (resultPair.second.isValid) {
                clearDraft()
                errorBanner = null
                statusBanner = "${SupportedLanguageCatalog.findByCode(activeLangCode).englishName} translation saved and published to students."
                Toast.makeText(context, statusBanner, Toast.LENGTH_SHORT).show()
                onUpdated()
            } else {
                statusBanner = null
                errorBanner = resultPair.second.errorMessage
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isFetching) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = RectangleShape,
            color = Color(0xFFF6F9FC),
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDE9FE))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "URL Article 2-Language Review",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1E1B4B)
                        )
                        Text(
                            text = sourceUrl,
                            fontSize = 11.sp,
                            color = Color(0xFF4338CA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismiss, enabled = !isFetching) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = null,
                            tint = Color(0xFF312E81)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Back",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF312E81)
                        )
                    }
                }

                // Fetch & Translate Action + Status Bar
                Surface(
                    color = Color(0xFFEEF2FF),
                    border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                enabled = !isFetching,
                                onClick = {
                                    isFetching = true
                                    errorBanner = null
                                    statusBanner = null
                                    scope.launch {
                                        val codes = languages.map { it.code }
                                        when (val t = target) {
                                            is UrlReviewTarget.WebUrl -> {
                                                val (updated, res) = UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                                                    context = context,
                                                    urlModel = t.model,
                                                    targetLanguageCodes = codes,
                                                    isUniversalCa = t.isUniversalCa,
                                                    forceRefresh = false
                                                )
                                                val editor = draftPreferences.edit()
                                                (res.preparedLanguages + activeLangCode).distinct().forEach { langCode ->
                                                    editor.remove("admin_url_editor_draft_${itemId}_${langCode}")
                                                }
                                                editor.apply()
                                                target = t.copy(model = updated)
                                                statusBanner = "Prepared ${res.preparedLanguages.size} translation(s) (cache hits: ${res.reusedFromCacheCount})."
                                                if (res.fetchError != null || res.failedLanguages.isNotEmpty() || res.persistenceError != null) {
                                                    errorBanner = listOfNotNull(res.fetchError, res.failedLanguages.values.firstOrNull(), res.persistenceError).joinToString(" • ")
                                                }
                                            }
                                            is UrlReviewTarget.ExternalCa -> {
                                                val (updated, res) = UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
                                                    context = context,
                                                    article = t.article,
                                                    targetLanguageCodes = codes,
                                                    forceRefresh = false
                                                )
                                                val editor = draftPreferences.edit()
                                                (res.preparedLanguages + activeLangCode).distinct().forEach { langCode ->
                                                    editor.remove("admin_url_editor_draft_${itemId}_${langCode}")
                                                }
                                                editor.apply()
                                                target = t.copy(article = updated)
                                                statusBanner = "Prepared ${res.preparedLanguages.size} translation(s) (cache hits: ${res.reusedFromCacheCount})."
                                                if (res.fetchError != null || res.failedLanguages.isNotEmpty() || res.persistenceError != null) {
                                                    errorBanner = listOfNotNull(res.fetchError, res.failedLanguages.values.firstOrNull(), res.persistenceError).joinToString(" • ")
                                                }
                                            }
                                        }
                                        isFetching = false
                                        onUpdated()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("url_dialog_fetch_translate_btn")
                            ) {
                                if (isFetching) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Fetching and translating article"
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Fetching & Translating...", fontSize = 12.sp)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Fetch & Translate (2 Langs)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Language pills showing Approval state
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(languages, key = { it.code }) { lang ->
                                val st = readStatusForLang(target, lang.code)
                                val selected = activeLangCode == lang.code
                                FilterChip(
                                    selected = selected,
                                    onClick = { activeLangCode = lang.code },
                                    label = {
                                        Text(
                                            text = "${lang.nativeLabel} • ${st.label}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = translationStatusBadgeColors(st).first
                                    ),
                                    modifier = Modifier.testTag("url_dialog_lang_${lang.code}")
                                )
                            }
                        }

                        // Mode Tabs: Preview | Edit & Verify | Visibility
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Preview", "Edit & Verify", "Visibility").forEachIndexed { idx, label ->
                                val sel = dialogMode == idx
                                Surface(
                                    onClick = { dialogMode = idx },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) Color(0xFF4F46E5) else Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, if (sel) Color(0xFF4338CA) else Color(0xFFC7D2FE)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("url_dialog_mode_$idx")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) Color.White else Color(0xFF312E81),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        statusBanner?.let {
                            Text(it, fontSize = 11.5.sp, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                        }
                        draftStatus?.let {
                            Text(it, fontSize = 11.sp, color = Color(0xFF475569))
                        }
                        errorBanner?.let {
                            Text(it, fontSize = 11.5.sp, color = Color(0xFFB91C1C), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeLangMeta = SupportedLanguageCatalog.findByCode(activeLangCode)
                    val activeStatus = readStatusForLang(target, activeLangCode)

                    when (dialogMode) {
                        0 -> {
                            // Preview Formatted Original / Translated Article
                            val (pTitle, pSummary, pContent) = readFieldsForLang(target, activeLangCode)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFAFDFF),
                                border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides LayoutDirection.Ltr
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${activeLangMeta.englishName} (${activeLangMeta.nativeLabel}) • ${activeStatus.label}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (activeStatus == TranslationWorkflowStatus.APPROVED) Color(0xFF059669) else Color(0xFFD97706)
                                        )
                                        if (sourceUrl.isNotBlank()) {
                                            Text(
                                                text = "Original URL: $sourceUrl",
                                                fontSize = 11.sp,
                                                color = Color(0xFF4338CA),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val (isPartial, extWarn) = when (val t = target) {
                                            is UrlReviewTarget.WebUrl -> t.model.isPartialExtraction to t.model.extractionWarning
                                            is UrlReviewTarget.ExternalCa -> t.article.isPartialExtraction to t.article.extractionWarning
                                        }
                                        if (isPartial || extWarn.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFFFF7ED),
                                                border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = extWarn.ifBlank { "Partial web extraction — verify/paste missing content before approving." },
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF9A3412),
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        }
                                        heroImages.firstOrNull()?.let { imgUrl ->
                                            AppFhdImage(
                                                imageUrl = imgUrl,
                                                contentDescription = pTitle,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(170.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                        Text(
                                            text = pTitle.ifBlank { "(No title in ${activeLangMeta.englishName})" },
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0F172A),
                                            lineHeight = 25.sp
                                        )
                                        if (pSummary.isNotBlank()) {
                                            Text(
                                                text = pSummary,
                                                fontSize = 13.5.sp,
                                                color = Color(0xFF334155),
                                                lineHeight = 20.sp
                                            )
                                        }
                                        HorizontalDivider(color = Color(0xFFE2E8F0))
                                        if (pContent.isNotBlank()) {
                                            RichFormattedText(
                                                rawText = pContent,
                                                baseColor = Color(0xFF1E293B),
                                                languageCode = activeLangCode
                                            )
                                        } else {
                                            Text(
                                                text = "Article body not fetched yet. Tap 'Fetch & Translate (2 Langs)' above to load original formatted content.",
                                                fontSize = 12.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Edit, Verify Accuracy, Approve/Publish, Reject
                            Text(
                                text = "Editing: ${activeLangMeta.englishName} (${activeLangMeta.nativeLabel}) • Current: ${activeStatus.label}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            CompositionLocalProvider(
                                LocalLayoutDirection provides LayoutDirection.Ltr
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = editTitle,
                                        onValueChange = { editTitle = it },
                                        label = { Text("${activeLangMeta.englishName} Title") },
                                        modifier = Modifier.fillMaxWidth().testTag("url_dialog_edit_title")
                                    )
                                    OutlinedTextField(
                                        value = editSummary,
                                        onValueChange = { editSummary = it },
                                        label = { Text("${activeLangMeta.englishName} Summary") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth().testTag("url_dialog_edit_summary")
                                    )
                                    UrlRichTextToolbar(
                                        onAction = { action ->
                                            if (action == UrlRichTextAction.LINK || action == UrlRichTextAction.IMAGE) {
                                                pendingRichTextAction = action
                                                richTextUrlInput = ""
                                            } else {
                                                editContentField = applyUrlRichTextAction(editContentField, action)
                                            }
                                        }
                                    )
                                    OutlinedTextField(
                                        value = editContentField,
                                        onValueChange = { editContentField = it },
                                        label = { Text("${activeLangMeta.englishName} Formatted Body") },
                                        minLines = 10,
                                        modifier = Modifier.fillMaxWidth().testTag("url_dialog_edit_body")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { saveCurrentEdit() },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("url_dialog_save_edit_btn")
                                ) {
                                    Text("Save Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = { verifyCurrentEdit() },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("url_dialog_verify_btn")
                                ) {
                                    Text("Verify Script", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedButton(
                                onClick = { showHistoryDialog = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("url_dialog_history_btn")
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Version History & Restore (${activeLangMeta.code.uppercase()})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                enabled = !isSavingApproval,
                                onClick = { approveCurrentEdit() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("url_dialog_approve_btn")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isSavingApproval) "Saving ${activeLangMeta.englishName}..." else "Verify, Approve & Publish ${activeLangMeta.englishName}",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (activeLangCode != "en") {
                                OutlinedTextField(
                                    value = rejectionNoteInput,
                                    onValueChange = { rejectionNoteInput = it },
                                    label = { Text("Rejection note (optional reason for unpublishing/rejecting)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("url_dialog_reject_note")
                                )
                                OutlinedButton(
                                    onClick = {
                                        target = when (val t = target) {
                                            is UrlReviewTarget.WebUrl -> t.copy(
                                                model = UrlArticleContentEngine.rejectWebUrlTranslation(
                                                    context = context,
                                                    urlModel = t.model,
                                                    languageCode = activeLangCode,
                                                    rejectionNote = rejectionNoteInput,
                                                    isUniversalCa = t.isUniversalCa
                                                )
                                            )
                                            is UrlReviewTarget.ExternalCa -> t.copy(
                                                article = UrlArticleContentEngine.rejectCurrentAffairTranslation(
                                                    article = t.article,
                                                    languageCode = activeLangCode,
                                                    rejectionNote = rejectionNoteInput
                                                )
                                            )
                                        }
                                        statusBanner = "${activeLangMeta.englishName} translation marked REJECTED (hidden from students)."
                                        errorBanner = null
                                        onUpdated()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("url_dialog_reject_btn")
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reject Translation (Hide from Students)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        2 -> {
                            // Independent Visibility Controls (This Article + Multi-App Overrides)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Show Translations for This Article", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                            Text(
                                                text = if (!translationHidden) {
                                                    "Approved translations can be selected inside this article."
                                                } else {
                                                    "All translations HIDDEN for this article (original English only)."
                                                },
                                                fontSize = 11.5.sp,
                                                color = if (!translationHidden) Color(0xFF059669) else Color(0xFFDC2626)
                                            )
                                        }
                                        Switch(
                                            checked = !translationHidden,
                                            onCheckedChange = { show ->
                                                target = when (val t = target) {
                                                    is UrlReviewTarget.WebUrl -> t.copy(
                                                        model = UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                                            context = context,
                                                            urlModel = t.model,
                                                            translationHidden = !show,
                                                            hiddenAppIds = hiddenApps,
                                                            isUniversalCa = t.isUniversalCa
                                                        )
                                                    )
                                                    is UrlReviewTarget.ExternalCa -> t.copy(
                                                        article = UrlArticleContentEngine.setCurrentAffairTranslationVisibility(
                                                            article = t.article,
                                                            translationHidden = !show,
                                                            hiddenAppIds = hiddenApps
                                                        )
                                                    )
                                                }
                                                onUpdated()
                                            },
                                            modifier = Modifier.testTag("url_dialog_article_vis_switch")
                                        )
                                    }

                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    Text(
                                        text = "Per-App Translation Visibility Override for This Article",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF334155)
                                    )
                                    Text(
                                        text = "Uncheck any app to hide translations on that specific Exam App while keeping other apps unaffected.",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    SampleData.appsListState.forEach { app ->
                                        val isHiddenHere = app.id.lowercase() in hiddenApps.map { it.lowercase() }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val nextHidden = if (isHiddenHere) {
                                                        hiddenApps.filterNot { it.equals(app.id, ignoreCase = true) }
                                                    } else {
                                                        (hiddenApps + app.id.lowercase()).distinct()
                                                    }
                                                    target = when (val t = target) {
                                                        is UrlReviewTarget.WebUrl -> t.copy(
                                                            model = UrlArticleContentEngine.setWebUrlTranslationVisibility(
                                                                context = context,
                                                                urlModel = t.model,
                                                                translationHidden = translationHidden,
                                                                hiddenAppIds = nextHidden,
                                                                isUniversalCa = t.isUniversalCa
                                                            )
                                                        )
                                                        is UrlReviewTarget.ExternalCa -> t.copy(
                                                            article = UrlArticleContentEngine.setCurrentAffairTranslationVisibility(
                                                                article = t.article,
                                                                translationHidden = translationHidden,
                                                                hiddenAppIds = nextHidden
                                                            )
                                                        )
                                                    }
                                                    onUpdated()
                                                }
                                        ) {
                                            Checkbox(
                                                checked = !isHiddenHere,
                                                onCheckedChange = null
                                            )
                                            Text(
                                                text = "${app.name} (${app.id})",
                                                fontSize = 12.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { dialogMode = 0 },
                            modifier = Modifier.widthIn(min = 112.dp).heightIn(min = 44.dp)
                        ) {
                            Text("Preview", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                dialogMode = 1
                                verifyCurrentEdit()
                            },
                            modifier = Modifier.widthIn(min = 112.dp).heightIn(min = 44.dp)
                        ) {
                            Text("Review", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                dialogMode = 1
                                saveCurrentEdit()
                            },
                            modifier = Modifier.widthIn(min = 112.dp).heightIn(min = 44.dp).testTag("url_dialog_sticky_save_btn")
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            enabled = !isSavingApproval,
                            onClick = {
                                dialogMode = 1
                                approveCurrentEdit()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            modifier = Modifier.widthIn(min = 190.dp).heightIn(min = 44.dp).testTag("url_dialog_sticky_publish_btn")
                        ) {
                            Text(
                                text = if (isSavingApproval) "Publishing..." else "Approve & Publish",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRichTextAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingRichTextAction = null },
            title = {
                Text(if (action == UrlRichTextAction.LINK) "Add hyperlink" else "Add image")
            },
            text = {
                OutlinedTextField(
                    value = richTextUrlInput,
                    onValueChange = { richTextUrlInput = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = richTextUrlInput.isNotBlank(),
                    onClick = {
                        editContentField = applyUrlRichTextAction(
                            editContentField,
                            action,
                            richTextUrlInput.trim()
                        )
                        pendingRichTextAction = null
                    }
                ) {
                    Text("Insert")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRichTextAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showHistoryDialog) {
        TranslationVersionHistoryDialog(
            contentType = itemHistoryType,
            contentId = itemId,
            languageCode = activeLangCode,
            onDismiss = { showHistoryDialog = false },
            onRestored = {
                when (val t = target) {
                    is UrlReviewTarget.WebUrl -> {
                        SampleData.webUrlContentsState.find { it.id == t.model.id }?.let {
                            target = t.copy(model = it)
                        }
                    }
                    is UrlReviewTarget.ExternalCa -> {
                        SampleData.currentAffairsState.find { it.id == t.article.id }?.let {
                            target = t.copy(article = it)
                        }
                    }
                }
                onUpdated()
            }
        )
    }
}
