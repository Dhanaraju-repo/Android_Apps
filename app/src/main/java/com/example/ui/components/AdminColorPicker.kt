package com.example.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumVisualColorPicker(
    label: String,
    selectedColor: Long,
    onColorSelected: (Long) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val color = Color(selectedColor)
    
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF475569),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFFFCF7))
                .border(1.dp, Color(0xFFDFD2BC), RoundedCornerShape(10.dp))
                .clickable { showDialog = true }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Instant Preview Swatch
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(color)
                    .border(1.dp, Color.Black.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = String.format("#%06X", selectedColor and 0xFFFFFFL).uppercase(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2937),
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = "Tap to pick",
                    fontSize = 10.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.Palette,
                contentDescription = null,
                tint = Color(0xFF0F766E),
                modifier = Modifier.size(16.dp)
            )
        }
    }

    if (showDialog) {
        VisualColorPickerDialog(
            initialColor = selectedColor,
            onDismiss = { showDialog = false },
            onConfirm = {
                onColorSelected(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun VisualColorPickerDialog(
    initialColor: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var currentColor by remember { mutableLongStateOf(initialColor) }
    var redChannel by remember(currentColor) { mutableFloatStateOf(((currentColor shr 16) and 0xFF).toFloat()) }
    var greenChannel by remember(currentColor) { mutableFloatStateOf(((currentColor shr 8) and 0xFF).toFloat()) }
    var blueChannel by remember(currentColor) { mutableFloatStateOf((currentColor and 0xFF).toFloat()) }

    val updateFromRgb = { r: Float, g: Float, b: Float ->
        val rInt = r.toInt().coerceIn(0, 255)
        val gInt = g.toInt().coerceIn(0, 255)
        val bInt = b.toInt().coerceIn(0, 255)
        currentColor = 0xFF000000L or (rInt.toLong() shl 16) or (gInt.toLong() shl 8) or bInt.toLong()
    }
    
    val presetColors = listOf(
        // Modern Brand Colors
        0xFF2563EB, 0xFF3B82F6, 0xFF60A5FA, // Blues
        0xFF7C3AED, 0xFF8B5CF6, 0xFFA78BFA, // Violets
        0xFF059669, 0xFF10B981, 0xFF34D399, // Greens
        0xFFD97706, 0xFFF59E0B, 0xFFFBBF24, // Ambers
        0xFFDC2626, 0xFFEF4444, 0xFFF87171, // Reds
        0xFF0891B2, 0xFF06B6D4, 0xFF22D3EE, // Cyans
        0xFF4F46E5, 0xFF6366F1, 0xFF818CF8, // Indigos
        // Neutral / System Colors
        0xFF0F172A, 0xFF1E293B, 0xFF334155, // Dark Slates
        0xFFF8FAFC, 0xFFF1F5F9, 0xFFE2E8F0, // Light Slates
        0xFFFFFFFF, 0xFF000000, 0xFF64748B  // Basic
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Visual Colour Picker",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )

                // Live Colour Preview Card (No manual HEX entry field)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(currentColor))
                            .border(1.dp, Color.Black.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Selected Colour Preview",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF64748B)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                        ) {
                            Text(
                                text = String.format("#%06X", currentColor and 0xFFFFFF),
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Text("Selectable Colour Palettes", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                
                // Color Grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(38.dp),
                    modifier = Modifier.height(160.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(presetColors) { colorValue ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(colorValue))
                                .border(
                                    width = if (currentColor == colorValue) 3.dp else 1.dp,
                                    color = if (currentColor == colorValue) Color.Black else Color.Black.copy(alpha = 0.1f),
                                    shape = CircleShape
                                )
                                .clickable { 
                                    currentColor = colorValue
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentColor == colorValue) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = if (Color(colorValue).isDark()) Color.White else Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Custom Colour Selection Sliders
                Text("Custom Colour Mixer", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("R", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), modifier = Modifier.width(20.dp), fontSize = 12.sp)
                        Slider(
                            value = redChannel,
                            onValueChange = {
                                redChannel = it
                                updateFromRgb(redChannel, greenChannel, blueChannel)
                            },
                            valueRange = 0f..255f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFFDC2626), activeTrackColor = Color(0xFFEF4444)),
                            modifier = Modifier.weight(1f).height(28.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("G", fontWeight = FontWeight.Bold, color = Color(0xFF16A34A), modifier = Modifier.width(20.dp), fontSize = 12.sp)
                        Slider(
                            value = greenChannel,
                            onValueChange = {
                                greenChannel = it
                                updateFromRgb(redChannel, greenChannel, blueChannel)
                            },
                            valueRange = 0f..255f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF16A34A), activeTrackColor = Color(0xFF22C55E)),
                            modifier = Modifier.weight(1f).height(28.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("B", fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), modifier = Modifier.width(20.dp), fontSize = 12.sp)
                        Slider(
                            value = blueChannel,
                            onValueChange = {
                                blueChannel = it
                                updateFromRgb(redChannel, greenChannel, blueChannel)
                            },
                            valueRange = 0f..255f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF3B82F6)),
                            modifier = Modifier.weight(1f).height(28.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onConfirm(currentColor) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text("Apply Colour")
                    }
                }
            }
        }
    }
}

fun Color.isDark(): Boolean {
    val luminance = 0.299 * red + 0.587 * green + 0.114 * blue
    return luminance < 0.5
}
