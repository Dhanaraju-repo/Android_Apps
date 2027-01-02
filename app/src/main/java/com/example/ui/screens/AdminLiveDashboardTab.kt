package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.LiveDashboardConfig
import com.example.model.LiveDashboardMetricCardConfig
import com.example.model.parseHexColor
import com.example.ui.components.AppTargetSelector
import com.example.ui.components.PremiumVisualColorPicker

private fun hexToColorLong(hex: String, fallback: Color = Color(0xFF2563EB)): Long {
    val c = parseHexColor(hex, fallback)
    return (c.toArgb().toLong() and 0xFFFFFFFFL)
}

private fun colorLongToHex(colorLong: Long): String {
    return String.format("#%06X", (0xFFFFFFL and colorLong))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminLiveDashboardTab() {
    val context = LocalContext.current
    val activeApp = SampleData.getActiveApp()
    val persistedConfig = SampleData.getLiveDashboardConfigForApp(activeApp.id)
    var config by remember(activeApp.id, persistedConfig) { mutableStateOf(persistedConfig) }
    var targetAppIds by remember(activeApp.id, persistedConfig.targetAppIds) {
        mutableStateOf(persistedConfig.targetAppIds.ifEmpty { listOf(activeApp.id) })
    }
    var isApplying by remember { mutableStateOf(false) }
    var applyFailure by remember { mutableStateOf<String?>(null) }

    val showToastOnMain: (String, Int) -> Unit = { message, duration ->
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(context, message, duration).show()
        }
    }

    fun applyDashboardConfig() {
        if (isApplying) return
        if (targetAppIds.isEmpty()) {
            showToastOnMain("Please select at least one target app or choose All Apps.", Toast.LENGTH_SHORT)
            return
        }
        val updated = config.copy(targetAppIds = targetAppIds)

        val isAll = targetAppIds.contains("ALL")
        val targetList = if (isAll) {
            listOf("ALL", activeApp.id)
        } else {
            targetAppIds
        }
        val scopeLabel = when {
            isAll -> "All Apps"
            targetAppIds.size == 1 -> "1 Selected App"
            else -> "${targetAppIds.size} Selected Apps"
        }
        val pendingWrites = java.util.concurrent.atomic.AtomicInteger(targetList.size)
        val writeFailed = java.util.concurrent.atomic.AtomicBoolean(false)
        val writeErrors = java.util.concurrent.ConcurrentLinkedQueue<String>()
        isApplying = true
        applyFailure = null

        fun completeWrite() {
            if (pendingWrites.decrementAndGet() == 0) {
                isApplying = false
                if (writeFailed.get()) {
                    applyFailure = writeErrors.joinToString("; ")
                } else {
                    config = updated
                    SampleData.updateLiveDashboardConfig(updated, targetAppIds)
                    showToastOnMain("✅ Saved and applied Live Content Dashboard design to $scopeLabel!", Toast.LENGTH_SHORT)
                }
            }
        }

        targetList.forEach { appId ->
            com.example.util.FirebaseSyncManager.syncLiveDashboardConfigToFirestore(
                appId,
                updated.copy(targetAppIds = if (isAll) listOf("ALL") else targetAppIds),
                onSuccess = ::completeWrite,
                onFailure = { error ->
                    writeFailed.set(true)
                    writeErrors.add("$appId: ${error.message ?: "save failed"}")
                    android.util.Log.e("AdminLiveDashboard", "Unable to publish dashboard theme for $appId", error)
                    completeWrite()
                }
            )
        }
    }

    if (applyFailure != null) {
        AlertDialog(
            onDismissRequest = { applyFailure = null },
            title = { Text("Dashboard update failed", color = Color(0xFF991B1B)) },
            text = { Text(applyFailure ?: "Unable to apply dashboard settings.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        applyFailure = null
                        applyDashboardConfig()
                    },
                    enabled = !isApplying
                ) {
                    Text("Retry")
                }
            },
            dismissButton = {
                TextButton(onClick = { applyFailure = null }) {
                    Text("Dismiss")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6EE)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Pastel-Premium Hero Banner (Peach Surface)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFE0)),
                border = BorderStroke(1.dp, Color(0xFFF1CBA8)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFDE0C4)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DashboardCustomize,
                                contentDescription = null,
                                tint = Color(0xFF9A3412),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Content Dashboard Customizer",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF431407),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Colours, borders, live preview & multi-app targeting",
                                fontSize = 11.sp,
                                color = Color(0xFF7C2D12),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                SampleData.resetLiveDashboardConfig(activeApp.id)
                                config = SampleData.getLiveDashboardConfigForApp(activeApp.id)
                                targetAppIds = listOf(activeApp.id)
                                com.example.util.FirebaseSyncManager.syncLiveDashboardConfigToFirestore(
                                    activeApp.id,
                                    config,
                                    onSuccess = {
                                        showToastOnMain("Reset to Default Design!", Toast.LENGTH_SHORT)
                                    },
                                    onFailure = { error ->
                                        android.util.Log.e("AdminLiveDashboard", "Unable to reset dashboard theme", error)
                                        showToastOnMain("Could not reset dashboard theme.", Toast.LENGTH_LONG)
                                    }
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFD99562)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFFFFF8F2),
                                contentColor = Color(0xFF9A3412)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset Default", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = ::applyDashboardConfig,
                            enabled = !isApplying,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0F766E),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            if (isApplying) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 18.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Saving dashboard"
                                )
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isApplying) "Saving..." else "Save & Apply", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Section: Target App Scope (Direct compact card — no double-card padding!)
        item {
            AppTargetSelector(
                selectedTargetAppIds = targetAppIds,
                onTargetAppIdsChanged = {
                    targetAppIds = it
                    config = config.copy(targetAppIds = it)
                },
                title = "Target Apps for Dashboard Styling",
                subtitle = "Apply to One App, Multiple Apps, or All Apps"
            )
        }

        // Section: Live Interactive Preview (Lavender Pastel Surface)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF3EEFA)),
                border = BorderStroke(1.dp, Color(0xFFD6C7EC)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFF5B31A6), modifier = Modifier.size(17.dp))
                            Text(
                                text = "Live Interactive Preview",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = Color(0xFF2E1065),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFD9F2E6)) {
                            Text(
                                text = "Instant Preview",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0E5E45),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Embedded Live Component Preview
                    HomeLiveContentDashboard(
                        displaySubjects = SampleData.getSyllabusSubjectsForApp(SampleData.getActiveApp().id),
                        currentAppId = SampleData.getActiveApp().id,
                        config = config,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Section: Container Background, Border & Header Visual Colour Pickers (Soft Teal Pastel Surface)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F5F2)),
                border = BorderStroke(1.dp, Color(0xFFB5DDD5)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Container Background, Border & Header Settings", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF102A27))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.headerTitlePrefix,
                            onValueChange = { config = config.copy(headerTitlePrefix = it) },
                            label = { Text("Title Prefix") },
                            colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF0F766E)),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = config.headerTitleSuffix,
                            onValueChange = { config = config.copy(headerTitleSuffix = it) },
                            label = { Text("Title Suffix") },
                            colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF0F766E)),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    OutlinedTextField(
                        value = config.headerSubtitle,
                        onValueChange = { config = config.copy(headerSubtitle = it) },
                        label = { Text("Subtitle") },
                        colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF0F766E)),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Dashboard Title Text",
                                selectedColor = hexToColorLong(config.headerTitleColorHex, Color(0xFF8A3B12)),
                                onColorSelected = { config = config.copy(headerTitleColorHex = colorLongToHex(it)) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Dashboard Subtitle Text",
                                selectedColor = hexToColorLong(config.headerSubtitleColorHex, Color(0xFF7C4A2D)),
                                onColorSelected = { config = config.copy(headerSubtitleColorHex = colorLongToHex(it)) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Container Bg Start",
                                selectedColor = hexToColorLong(config.containerBgStart, Color(0xFFFFF1F2)),
                                onColorSelected = { config = config.copy(containerBgStart = colorLongToHex(it)) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Container Bg End",
                                selectedColor = hexToColorLong(config.containerBgEnd, Color(0xFFFFE4E6)),
                                onColorSelected = { config = config.copy(containerBgEnd = colorLongToHex(it)) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Container Border Colour",
                                selectedColor = hexToColorLong(config.containerBorderColor, Color(0xFFD4AF37)),
                                onColorSelected = { config = config.copy(containerBorderColor = colorLongToHex(it)) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            PremiumVisualColorPicker(
                                label = "Live Pulse Beacon Colour",
                                selectedColor = hexToColorLong(config.liveIndicatorColor, Color(0xFF10B981)),
                                onColorSelected = { config = config.copy(liveIndicatorColor = colorLongToHex(it)) }
                            )
                        }
                    }

                    // Border Thickness & Corner Radius Controls
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Container Border Thickness", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF102A27))
                            Text("${String.format("%.1f", config.containerBorderThicknessDp)} dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                        }
                        Slider(
                            value = config.containerBorderThicknessDp,
                            onValueChange = { config = config.copy(containerBorderThicknessDp = it) },
                            valueRange = 0.5f..4.0f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF0F766E), activeTrackColor = Color(0xFF0F766E)),
                            modifier = Modifier.height(28.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Container Corner Radius", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF102A27))
                            Text("${config.containerCornerRadiusDp.toInt()} dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                        }
                        Slider(
                            value = config.containerCornerRadiusDp,
                            onValueChange = { config = config.copy(containerCornerRadiusDp = it) },
                            valueRange = 8f..28f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF0F766E), activeTrackColor = Color(0xFF0F766E)),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }
        }

        // Section: Individual Card Editors with Visual Colour Pickers (Blush Pastel Surface)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFDF0F2)),
                border = BorderStroke(1.dp, Color(0xFFF0C4CD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Individual Dashboard Cards (Visual Colour Pickers)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF4C0D22))

                    Text("Card 1: Subjects (Prelims / All)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
                    MetricCardEditor(
                        cardConfig = config.subjectsCard,
                        onUpdate = { config = config.copy(subjectsCard = it) }
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text("Card 2: Units (Prelims / Mains)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
                    MetricCardEditor(
                        cardConfig = config.unitsCard,
                        onUpdate = { config = config.copy(unitsCard = it) }
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text("Card 3: Topics (General / Syllabus)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
                    MetricCardEditor(
                        cardConfig = config.topicsCard,
                        onUpdate = { config = config.copy(topicsCard = it) }
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text("Card 4: Practice Sets", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
                    MetricCardEditor(
                        cardConfig = config.practiceSetsCard,
                        onUpdate = { config = config.copy(practiceSetsCard = it) }
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text("Card 5: Total MCQs (All Questions)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1E293B))
                    MetricCardEditor(
                        cardConfig = config.totalMcqsCard,
                        onUpdate = { config = config.copy(totalMcqsCard = it) }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = ::applyDashboardConfig,
                        enabled = !isApplying,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E), contentColor = Color.White)
                    ) {
                        if (isApplying) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 18.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Saving dashboard"
                            )
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isApplying) "Saving..." else "Save & Apply Dashboard Customisation",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricCardEditor(
    cardConfig: LiveDashboardMetricCardConfig,
    onUpdate: (LiveDashboardMetricCardConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = cardConfig.title,
                onValueChange = { onUpdate(cardConfig.copy(title = it)) },
                label = { Text("Card Title") },
                colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFBE185D)),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = cardConfig.overrideValue?.toString() ?: "",
                onValueChange = { input ->
                    val parsed = input.toIntOrNull()
                    onUpdate(cardConfig.copy(overrideValue = parsed))
                },
                label = { Text("Count Override") },
                placeholder = { Text("Auto") },
                colors = com.example.ui.components.adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFFBE185D)),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                PremiumVisualColorPicker(
                    label = "Card Background",
                    selectedColor = hexToColorLong(cardConfig.bgGradientStart, Color(0xFFFFF7ED)),
                    onColorSelected = {
                        val hex = colorLongToHex(it)
                        onUpdate(cardConfig.copy(bgGradientStart = hex, bgGradientEnd = hex))
                    }
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                PremiumVisualColorPicker(
                    label = "Card Border",
                    selectedColor = hexToColorLong(cardConfig.borderColor, Color(0xFFF97316)),
                    onColorSelected = {
                        val hex = colorLongToHex(it)
                        onUpdate(cardConfig.copy(borderColor = hex, accentGlowColor = hex))
                    }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                PremiumVisualColorPicker(
                    label = "Badge Colour",
                    selectedColor = hexToColorLong(cardConfig.badgeBgColor, Color(0xFFEA580C)),
                    onColorSelected = {
                        val hex = colorLongToHex(it)
                        onUpdate(cardConfig.copy(badgeBgColor = hex))
                    }
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                PremiumVisualColorPicker(
                    label = "Title & Count Text",
                    selectedColor = hexToColorLong(cardConfig.textColor, Color(0xFF9A3412)),
                    onColorSelected = {
                        val hex = colorLongToHex(it)
                        onUpdate(cardConfig.copy(textColor = hex))
                    }
                )
            }
        }
    }
}
