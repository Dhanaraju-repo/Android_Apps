package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.parseHexColor
import com.example.util.ContentDesignStudioManager

/**
 * Reusable Admin Panel Premium Gradient Theme Selector + Live Card Preview for
 * Subject, Unit, and Topic creation/editing dialogs.
 *
 * Enforces strict display priority:
 * 1. Uploaded image (when present)
 * 2. Admin-selected premium gradient theme
 * 3. Default premium gradient theme
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PremiumCardThemeSelector(
    entityLabel: String,
    cardTitle: String,
    imageUrl: String,
    selectedThemeName: String,
    onThemeSelected: (String) -> Unit,
    defaultIndex: Int = 0,
    statsPills: List<String> = emptyList(),
    nameFontSizeSp: Float = 0f,
    onNameFontSizeChange: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val presets = ContentDesignStudioManager.premiumGradients
    val hasImage = imageUrl.trim().isNotBlank()
    val effectivePreset = remember(selectedThemeName, defaultIndex) {
        ContentDesignStudioManager.resolvePremiumGradientPreset(
            selectedThemeName = selectedThemeName,
            defaultIndex = defaultIndex
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFF5F7), // Soft pink background matching Learning Academy theme
        border = BorderStroke(1.dp, Color(0xFFFBCFE8)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = Color(0xFFBE185D),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$entityLabel Card Theme",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (hasImage) Color(0xFFDBEAFE) else Color(0xFFFCE7F3)
                ) {
                    Text(
                        text = when {
                            hasImage -> "Image Active"
                            selectedThemeName.isNotBlank() -> selectedThemeName
                            else -> "Default Theme"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hasImage) Color(0xFF1D4ED8) else Color(0xFFBE185D),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Live Card Preview matching unified Ancient History card layout
            EntityGradientCardPreview(
                cardTitle = cardTitle.ifBlank { "Untitled $entityLabel" },
                imageUrl = imageUrl,
                preset = effectivePreset,
                statsPills = statsPills.ifEmpty {
                    when (entityLabel.lowercase()) {
                        "subject" -> listOf("4 Units", "12 Topics", "180 MCQs")
                        "unit" -> listOf("6 Topics", "90 MCQs")
                        else -> listOf("3 Sets", "50 MCQs")
                    }
                },
                nameFontSizeSp = nameFontSizeSp
            )

            // Independent per-card Name Text Size Controls (preserves all colour selections)
            if (onNameFontSizeChange != null) {
                val effectiveSizeSp = if (nameFontSizeSp > 0f) nameFontSizeSp.coerceIn(12f, 32f) else 17f
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFFBCFE8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_font_size_controls_${entityLabel.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FormatSize,
                                    contentDescription = null,
                                    tint = Color(0xFFBE185D),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "$entityLabel Name Text Size",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFFCE7F3)
                                ) {
                                    Text(
                                        text = if (nameFontSizeSp > 0f) "${effectiveSizeSp.toInt()} sp" else "Auto (${effectiveSizeSp.toInt()} sp)",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFBE185D),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (nameFontSizeSp > 0f) {
                                    TextButton(
                                        onClick = { onNameFontSizeChange(0f) },
                                        modifier = Modifier.padding(start = 2.dp)
                                    ) {
                                        Text("Reset", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val next = (effectiveSizeSp - 1f).coerceIn(12f, 32f)
                                    onNameFontSizeChange(next)
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFCE7F3))
                                    .testTag("card_font_size_dec_${entityLabel.lowercase()}")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease font size", tint = Color(0xFFBE185D), modifier = Modifier.size(16.dp))
                            }
                            Slider(
                                value = effectiveSizeSp,
                                onValueChange = { onNameFontSizeChange(it.coerceIn(12f, 32f)) },
                                valueRange = 12f..32f,
                                steps = 19,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFBE185D),
                                    activeTrackColor = Color(0xFFEC4899)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val next = (effectiveSizeSp + 1f).coerceIn(12f, 32f)
                                    onNameFontSizeChange(next)
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFCE7F3))
                                    .testTag("card_font_size_inc_${entityLabel.lowercase()}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase font size", tint = Color(0xFFBE185D), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (hasImage) {
                Text(
                    text = "Uploaded image takes priority. Selected gradient is saved safely as the fallback if the image is removed.",
                    fontSize = 10.5.sp,
                    color = Color(0xFF475569)
                )
            } else {
                Text(
                    text = "No image uploaded — the selected premium gradient will appear on the $entityLabel card.",
                    fontSize = 10.5.sp,
                    color = Color(0xFF475569)
                )
            }

            // Predefined 10 Premium Gradients + Default Auto chip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isAutoSelected = selectedThemeName.isBlank()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isAutoSelected) Color(0xFF1E293B) else Color.White,
                    border = BorderStroke(
                        width = if (isAutoSelected) 1.5.dp else 1.dp,
                        color = if (isAutoSelected) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                    ),
                    modifier = Modifier
                        .clickable { onThemeSelected("") }
                        .testTag("card_theme_default")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isAutoSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "Default",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAutoSelected) Color.White else Color(0xFF334155)
                        )
                    }
                }

                presets.forEach { preset ->
                    val isSelected = selectedThemeName.equals(preset.name, ignoreCase = true)
                    val startColor = parseHexColor(preset.startHex, Color(0xFF1D4ED8))
                    val endColor = parseHexColor(preset.endHex, Color(0xFF3B82F6))
                    val borderColor = parseHexColor(preset.borderHex, Color(0xFF93C5FD))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(startColor, endColor),
                                    start = Offset(0f, 0f),
                                    end = Offset(240f, 120f)
                                )
                            )
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF0F172A) else borderColor,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onThemeSelected(preset.name) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("card_theme_${preset.name.lowercase().replace(' ', '_')}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = startColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                            Text(
                                text = preset.name,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EntityGradientCardPreview(
    cardTitle: String,
    imageUrl: String,
    preset: ContentDesignStudioManager.PremiumCardGradientPreset,
    statsPills: List<String>,
    nameFontSizeSp: Float = 0f,
    modifier: Modifier = Modifier
) {
    val startColor = remember(preset.startHex) { parseHexColor(preset.startHex, Color(0xFF1D4ED8)) }
    val endColor = remember(preset.endHex) { parseHexColor(preset.endHex, Color(0xFF3B82F6)) }
    val borderColor = remember(preset.borderHex) { parseHexColor(preset.borderHex, Color(0xFF93C5FD)) }
    val shape = RoundedCornerShape(16.dp)
    val cleanImage = imageUrl.trim()
    val previewTitleSp = if (nameFontSizeSp > 0f) nameFontSizeSp.coerceIn(12f, 32f) else 17f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
            .shadow(elevation = 2.dp, shape = shape, clip = false)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(startColor, endColor),
                    start = Offset(0f, 0f),
                    end = Offset(800f, 500f)
                )
            )
            .border(1.2.dp, borderColor, shape)
    ) {
        if (cleanImage.isNotBlank()) {
            AppFhdImage(
                imageUrl = cleanImage,
                contentDescription = cardTitle,
                contentScale = ContentScale.Crop,
                preserveAspectRatio = false,
                cacheBustKey = "theme_preview_${cleanImage.hashCode()}",
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = cardTitle,
                    fontSize = previewTitleSp.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    statsPills.take(3).forEach { pill ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.94f)
                        ) {
                            Text(
                                text = pill,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
