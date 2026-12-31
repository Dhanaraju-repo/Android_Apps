package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.WebUrlContentModel
import com.example.util.ExternalArticleUtils
import com.example.util.UniversalCurrentAffairsManager

@Composable
fun LinkedArticleOverlay(
    linkUrl: String,
    fallbackTitle: String = "Linked Article",
    onDismiss: () -> Unit
) {
    val activeAppId by SampleData.currentActiveAppId
    val internalArticleId = remember(linkUrl) {
        linkUrl.trim().removePrefix("learning://article/").trim().takeIf {
            linkUrl.trim().startsWith("learning://article/", ignoreCase = true)
        }
    }
    val normalizedLinkUrl = remember(linkUrl, internalArticleId) {
        if (internalArticleId == null) ExternalArticleUtils.normalizeExternalArticleUrl(linkUrl) else ""
    }
    val matchedExternal = remember(
        normalizedLinkUrl,
        internalArticleId,
        activeAppId,
        SampleData.currentAffairsState.size
    ) {
        SampleData.currentAffairsState.firstOrNull { candidate ->
            candidate.isExternalArticle &&
                !candidate.isArchived &&
                (candidate.status.equals("PUBLISHED", ignoreCase = true) || candidate.status.isBlank()) &&
                (candidate.appId.isBlank() || candidate.appId.equals(activeAppId, ignoreCase = true) ||
                    candidate.mappedAppIds.contains(activeAppId)) && (
                internalArticleId != null && (
                    candidate.id.equals(internalArticleId, ignoreCase = true) ||
                        sha256LinkedArticleId(candidate.id).equals(internalArticleId, ignoreCase = true) ||
                        sha256LinkedArticleId(candidate.externalUrl.ifBlank { candidate.sourceUrl.orEmpty() })
                            .equals(internalArticleId, ignoreCase = true)
                    ) ||
                    normalizedLinkUrl.isNotBlank() &&
                    ExternalArticleUtils.normalizeExternalArticleUrl(
                        candidate.externalUrl.ifBlank { candidate.sourceUrl.orEmpty() }
                    ).equals(normalizedLinkUrl, ignoreCase = true)
                )
        }
    }
    val existingUniversal = remember(
        normalizedLinkUrl,
        internalArticleId,
        activeAppId,
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.size
    ) {
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.firstOrNull { doc ->
            (doc.appId.isBlank() || doc.appId.equals("ALL", ignoreCase = true) ||
                doc.appId.equals(activeAppId, ignoreCase = true)) &&
                matchesLinkedPage(doc, normalizedLinkUrl, internalArticleId)
        }
    }
    val existingAppUrl = remember(
        normalizedLinkUrl,
        internalArticleId,
        activeAppId,
        SampleData.webUrlContentsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        val cleanActive = com.example.util.TenantAuthManager.normalizeInternalAppId(activeAppId)
        val candidates = SampleData.webUrlContentsState.filter { doc ->
            val docApp = com.example.util.TenantAuthManager.normalizeInternalAppId(doc.appId)
            (docApp.equals(cleanActive, ignoreCase = true) ||
                doc.appId.equals("ALL", ignoreCase = true) ||
                doc.appId.isBlank()) &&
                matchesLinkedPage(doc, normalizedLinkUrl, internalArticleId)
        }
        // Prefer published & edited sub-link content over older or unpublished entries
        candidates
            .sortedWith(
                compareByDescending<WebUrlContentModel> { it.isPublished && it.isApprovedForStudent() }
                    .thenByDescending { it.isSubLink }
                    .thenByDescending { it.updatedAt }
            )
            .firstOrNull()
    }
    // Prefer an app-scoped edited/published sub-link over a universal fallback when both exist
    val existing = existingAppUrl?.takeIf { it.isPublished && it.content.isNotBlank() }
        ?: existingUniversal
        ?: existingAppUrl
    val targetDoc = existing ?: if (internalArticleId == null) {
        WebUrlContentModel(
            id = "linked_article_${normalizedLinkUrl.hashCode()}",
            appId = activeAppId,
            title = fallbackTitle.ifBlank { "Linked Article" },
            url = linkUrl,
            normalizedUrl = normalizedLinkUrl,
            sourceHost = runCatching { android.net.Uri.parse(linkUrl).host ?: "article" }.getOrDefault("article"),
            isPublished = true,
            reviewStatus = "APPROVED",
            uploadedAt = System.currentTimeMillis()
        )
    } else null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.92f)
                    .widthIn(max = 920.dp)
                    .clip(RoundedCornerShape(24.dp)),
                color = CaPalette.IvoryBg,
                tonalElevation = 8.dp,
                shadowElevation = 18.dp
            ) {
                if (internalArticleId != null && targetDoc == null && matchedExternal == null) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Linked Article Unavailable", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 18.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("This linked page is unavailable or not approved for this app.", fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        FilledTonalButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Close")
                        }
                    }
                } else if (matchedExternal != null) {
                    ExternalArticleReaderScreen(
                        article = matchedExternal,
                        onBack = onDismiss,
                        onHome = onDismiss
                    )
                } else if (targetDoc != null) {
                    WebUrlArticleReaderScreen(
                        urlDocId = targetDoc.id,
                        isUniversalCa = existingUniversal != null,
                        fallbackUrlDoc = targetDoc,
                        levelLabel = "LINKED ARTICLE",
                        onBack = onDismiss,
                        onHome = onDismiss
                    )
                }
            }
        }
    }
}

private fun matchesLinkedPage(
    doc: WebUrlContentModel,
    normalizedUrl: String,
    internalArticleId: String?
): Boolean {
    if (internalArticleId != null) {
        return sha256LinkedArticleId(doc.url).equals(internalArticleId, ignoreCase = true) ||
            sha256LinkedArticleId(doc.normalizedUrl).equals(internalArticleId, ignoreCase = true)
    }
    val candidateUrl = ExternalArticleUtils.normalizeExternalArticleUrl(
        doc.normalizedUrl.ifBlank { doc.url }
    )
    return normalizedUrl.isNotBlank() && candidateUrl.equals(normalizedUrl, ignoreCase = true)
}

private fun sha256LinkedArticleId(value: String): String {
    if (value.isBlank()) return ""
    return java.security.MessageDigest.getInstance("SHA-256")
        .digest(value.trim().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
        .take(16)
}
