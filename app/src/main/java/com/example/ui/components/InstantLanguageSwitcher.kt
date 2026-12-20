package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SupportedLanguage
import com.example.ui.theme.applyLanguageTypography

/**
 * High-contrast, 1-tap instant segmented language switcher strictly for MCQs and Articles.
 * Displays strictly English (primary/default) and the app's official second language (Mother Tongue / Hindi).
 */
@Composable
fun InstantLanguageSwitcher(
    supportedLanguages: List<SupportedLanguage>,
    selectedLanguageCode: String,
    accentColor: Color = Color(0xFF2563EB),
    compact: Boolean = false,
    showContainer: Boolean = true,
    modifier: Modifier = Modifier,
    onLanguageSelected: (String) -> Unit
) {
    val visibleLanguages = remember(supportedLanguages) {
        supportedLanguages
            .filter { !com.example.util.LanguagePolicyEngine.isRemovedLegacyLanguage(it.code) }
            .distinctBy { it.code.lowercase() }
            .take(2)
    }
    if (visibleLanguages.isEmpty()) return

    val switcherContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            visibleLanguages.forEach { lang ->
                val isSelected = lang.code.equals(selectedLanguageCode, ignoreCase = true)
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) accentColor else Color.Transparent,
                    animationSpec = tween(160),
                    label = "LangChipBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFF334155),
                    animationSpec = tween(160),
                    label = "LangChipFg"
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = bgColor,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = if (compact) 54.dp else 72.dp,
                            minHeight = if (compact) 34.dp else 38.dp
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .testTag("lang_switch_${lang.code}")
                        .clickable { onLanguageSelected(lang.code) }
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (compact) 8.dp else 11.dp,
                            vertical = if (compact) 6.dp else 7.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isSelected && !compact) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        val labelStyle = applyLanguageTypography(
                            base = LocalTextStyle.current.copy(
                                color = contentColor,
                                fontSize = if (compact) 11.5.sp else 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            languageCode = lang.code,
                            preferCompactUi = true
                        )
                        Text(
                            text = lang.nativeLabel,
                            style = labelStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showContainer) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFF1F5F9),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
            shadowElevation = if (compact) 1.dp else 2.dp,
            modifier = modifier.testTag("mcq_language_switcher")
        ) {
            switcherContent()
        }
    } else {
        Row(
            modifier = modifier.testTag("mcq_language_switcher"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            switcherContent()
        }
    }
}

