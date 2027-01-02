package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared Freemium + VIP Article Preview & Unlock CTA for Current Affairs articles.
 *
 * Rules:
 * - Free users see article title, image, summary, and a clean permitted preview (~30% / ~400 chars).
 * - When scrolled to the end of the preview, displays the stylish colourful button:
 *   "Unlock Full Article – Go VIP" navigating to the existing Subscription screen.
 * - ZERO ads are ever displayed inside or around this prompt.
 * - VIP subscribers bypass this completely and read the full article ad-free.
 */
object CurrentAffairsPaywallHelper {
    const val UNLOCK_CTA_TEXT = "Unlock Full Article – Go VIP"
    const val MIN_LENGTH_FOR_GATING = 220
    private const val MAX_PREVIEW_CHARS = 420
    private const val MIN_PREVIEW_CHARS = 140
    private const val PREVIEW_RATIO = 0.32

    fun shouldGateArticle(isVip: Boolean, fullContent: String): Boolean =
        !isVip && fullContent.trim().length > MIN_LENGTH_FOR_GATING

    fun buildPreviewContent(fullContent: String): String {
        val cleaned = fullContent.trim()
        if (cleaned.length <= MIN_LENGTH_FOR_GATING) return cleaned

        val target = (cleaned.length * PREVIEW_RATIO).toInt()
            .coerceIn(MIN_PREVIEW_CHARS, MAX_PREVIEW_CHARS)
            .coerceAtMost(cleaned.length)

        // Prefer stopping at a paragraph break inside a reasonable window
        val paragraphBreak = cleaned.indexOf("\n\n", startIndex = (target * 0.6).toInt())
        if (paragraphBreak in MIN_PREVIEW_CHARS..MAX_PREVIEW_CHARS) {
            return cleaned.substring(0, paragraphBreak).trimEnd()
        }

        // Otherwise stop cleanly at a sentence boundary
        val windowEnd = (target + 80).coerceAtMost(cleaned.length)
        val sentenceIdx = cleaned.substring(0, windowEnd).let { slice ->
            maxOf(
                slice.lastIndexOf(". "),
                slice.lastIndexOf(".\n"),
                slice.lastIndexOf("? "),
                slice.lastIndexOf("! "),
                slice.lastIndexOf("। ")
            )
        }
        if (sentenceIdx >= MIN_PREVIEW_CHARS) {
            return cleaned.substring(0, sentenceIdx + 1).trimEnd()
        }

        // Fallback: stop on a word boundary so text never truncates mid-word
        val spaceIdx = cleaned.lastIndexOf(' ', startIndex = target)
        val cutAt = if (spaceIdx >= MIN_PREVIEW_CHARS / 2) spaceIdx else target
        return cleaned.substring(0, cutAt).trimEnd() + "…"
    }
}

@Composable
fun VipUnlockFullArticleCard(
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFFFF).copy(alpha = 0.15f),
            Color(0xFFF5F3FF),
            Color(0xFFFFF1F2),
            Color(0xFFFFFBEB)
        )
    )
    val buttonGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF7C3AED), // Royal Purple
            Color(0xFFDB2777), // Rose Pink
            Color(0xFFF59E0B)  // Golden Amber
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ca_vip_unlock_prompt")
    ) {
        // Soft fade overlay bridging the permitted preview to the VIP unlock card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFFF5F3FF).copy(alpha = 0.92f)
                        )
                    )
                )
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(1.5.dp, Color(0xFFD8B4FE)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardGradient)
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFEDE9FE),
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "VIP FULL ARTICLE ACCESS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp,
                            color = Color(0xFF6D28D9)
                        )
                    }
                }

                Text(
                    text = "Continue Reading the Complete Analysis",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E1B4B),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Free users can preview every Current Affairs article. Upgrade to VIP to read full exam-focused articles, key takeaways, all locked subjects, and enjoy a 100% ad-free experience.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFF475569),
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = onUnlockClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    contentPadding = PaddingValues(0.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(buttonGradient)
                        .testTag("ca_unlock_full_article_vip_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = CurrentAffairsPaywallHelper.UNLOCK_CTA_TEXT,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
