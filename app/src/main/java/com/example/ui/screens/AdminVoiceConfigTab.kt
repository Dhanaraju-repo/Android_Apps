package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SampleData
import com.example.ui.components.SpeechSpeedSelectorRow
import com.example.ui.components.VoicePastelColors
import com.example.voice.VoiceLanguageManager
import com.example.voice.VoiceLearningManager
import com.example.voice.model.VoiceAppAdminConfig
import com.example.voice.model.VoiceUsageMetrics
import kotlinx.coroutines.launch

/**
 * Admin Dashboard Tab 24: Voice Learning Management & Analytics.
 * Controls per-app Voice enable/disable, 2-language policy, default speed,
 * AI Tutor toggles, R2 cache retention, daily usage limits, and recognition error logs.
 * Never displays or stores any API secrets.
 */
@Composable
fun AdminVoiceConfigTab(
    selectedAppId: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        VoiceLearningManager.ensureInitialized(context)
    }

    val allApps = SampleData.appsListState
    var targetAppId by remember(selectedAppId) {
        mutableStateOf(
            if (selectedAppId == "ALL") {
                allApps.firstOrNull()?.id ?: "andhra-pradesh-appsc-group-2"
            } else {
                selectedAppId
            }
        )
    }

    var config by remember(targetAppId) {
        mutableStateOf(VoiceLearningManager.getAdminVoiceConfigForApp(targetAppId))
    }
    var usageMetrics by remember(targetAppId) {
        mutableStateOf(VoiceUsageMetrics(appId = targetAppId))
    }
    var isSaving by remember { mutableStateOf(false) }
    var appMenuExpanded by remember { mutableStateOf(false) }

    val errorLogs by VoiceLearningManager.errorLogs.collectAsStateWithLifecycle()

    LaunchedEffect(targetAppId) {
        config = VoiceLearningManager.getAdminVoiceConfigForApp(targetAppId)
        usageMetrics = VoiceLearningManager.getLocalUsageMetrics(targetAppId)
    }

    val permittedLanguages = remember(targetAppId) {
        VoiceLanguageManager.getPermittedLanguagesForApp(targetAppId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .imePadding()
            .testTag("admin_voice_config_tab"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // App picker
        Surface(
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(VoicePastelColors.LavenderCardBrush)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = VoicePastelColors.LavenderAccent)
                    Text(
                        text = "Voice Learning Admin Control",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VoicePastelColors.InkPrimary
                    )
                }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val selectedApp = allApps.firstOrNull { it.id == targetAppId }
                    Column {
                        Surface(
                            onClick = { appMenuExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("admin_voice_app_picker")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Configure app",
                                        fontSize = 11.sp,
                                        color = VoicePastelColors.InkSecondary
                                    )
                                    Text(
                                        text = selectedApp?.shortName?.ifBlank { selectedApp.name }
                                            ?: targetAppId,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = VoicePastelColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = "Choose app",
                                    tint = VoicePastelColors.LavenderAccent
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = appMenuExpanded,
                            onDismissRequest = { appMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 360.dp)
                        ) {
                            allApps.forEach { app ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            app.shortName.ifBlank { app.name },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    onClick = {
                                        targetAppId = app.id
                                        appMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("admin_voice_app_${app.id}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Usage Stats
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_usage_section")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceAdminSectionTitle("Usage overview")
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth < 520.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = {
                                VoiceStatPill("Minutes", "${usageMetrics.totalListeningMinutes}", Color(0xFFE0F2FE), Color(0xFF0369A1), Modifier.weight(1f))
                                VoiceStatPill("Sessions", "${usageMetrics.totalSessionsCount}", Color(0xFFEDE9FE), Color(0xFF6D28D9), Modifier.weight(1f))
                            })
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = {
                                VoiceStatPill("AI Tutor Qs", "${usageMetrics.totalAiTutorQueries}", Color(0xFFFCE7F3), Color(0xFFBE185D), Modifier.weight(1f))
                                VoiceStatPill("Errors", "${errorLogs.size}", Color(0xFFFFEDD5), Color(0xFFC2410C), Modifier.weight(1f))
                            })
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceStatPill("Minutes", "${usageMetrics.totalListeningMinutes}", Color(0xFFE0F2FE), Color(0xFF0369A1), Modifier.weight(1f))
                            VoiceStatPill("Sessions", "${usageMetrics.totalSessionsCount}", Color(0xFFEDE9FE), Color(0xFF6D28D9), Modifier.weight(1f))
                            VoiceStatPill("AI Tutor Qs", "${usageMetrics.totalAiTutorQueries}", Color(0xFFFCE7F3), Color(0xFFBE185D), Modifier.weight(1f))
                            VoiceStatPill("Errors", "${errorLogs.size}", Color(0xFFFFEDD5), Color(0xFFC2410C), Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Feature availability and access
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_features_section")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceAdminSectionTitle("Feature access")
                AdminVoiceToggleRow("Enable Voice Learning for This App", config.voiceEnabled) {
                    config = config.copy(voiceEnabled = it)
                }
                AdminVoiceToggleRow("Enable AI Voice Tutor (Worker Gemini)", config.aiTutorEnabled) {
                    config = config.copy(aiTutorEnabled = it)
                }
                AdminVoiceToggleRow("Enable Audio Lessons", config.audioLessonsEnabled) {
                    config = config.copy(audioLessonsEnabled = it)
                }
                AdminVoiceToggleRow("Enable Voice MCQ Practice", config.voiceMcqEnabled) {
                    config = config.copy(voiceMcqEnabled = it)
                }
                AdminVoiceToggleRow("Gate Paid Subjects Behind Pro Subscription", config.requireSubscriptionForPremiumSubjects) {
                    config = config.copy(requireSubscriptionForPremiumSubjects = it)
                }
                AdminVoiceToggleRow("Speak Approved Translations Only", config.requireApprovedTranslationsOnly) {
                    config = config.copy(requireApprovedTranslationsOnly = it)
                }
            }
        }

        // Playback and cache settings
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_playback_section")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceAdminSectionTitle("Playback & caching")
                AdminVoiceToggleRow("Enable R2 Audio Caching", config.r2AudioCacheEnabled) {
                    config = config.copy(r2AudioCacheEnabled = it)
                }
                Text(
                    text = "Default Speech Speed",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoicePastelColors.InkPrimary
                )
                SpeechSpeedSelectorRow(
                    selectedSpeed = config.defaultSpeechSpeed,
                    onSpeedSelected = { config = config.copy(defaultSpeechSpeed = it) }
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 600.dp
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = config.dailyAiTutorQueriesFree.toString(),
                                onValueChange = { v -> config = config.copy(dailyAiTutorQueriesFree = v.toIntOrNull() ?: 5) },
                                label = { Text("Free AI Limit/Day") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_voice_free_limit")
                            )
                            OutlinedTextField(
                                value = config.dailyAiTutorQueriesPro.toString(),
                                onValueChange = { v -> config = config.copy(dailyAiTutorQueriesPro = v.toIntOrNull() ?: 60) },
                                label = { Text("Pro AI Limit/Day") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_voice_pro_limit")
                            )
                            OutlinedTextField(
                                value = config.cacheRetentionDays.toString(),
                                onValueChange = { v -> config = config.copy(cacheRetentionDays = v.toIntOrNull() ?: 30) },
                                label = { Text("R2 Cache Days") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_voice_cache_days")
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = config.dailyAiTutorQueriesFree.toString(),
                                onValueChange = { v -> config = config.copy(dailyAiTutorQueriesFree = v.toIntOrNull() ?: 5) },
                                label = { Text("Free AI Limit/Day") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("admin_voice_free_limit")
                            )
                            OutlinedTextField(
                                value = config.dailyAiTutorQueriesPro.toString(),
                                onValueChange = { v -> config = config.copy(dailyAiTutorQueriesPro = v.toIntOrNull() ?: 60) },
                                label = { Text("Pro AI Limit/Day") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("admin_voice_pro_limit")
                            )
                            OutlinedTextField(
                                value = config.cacheRetentionDays.toString(),
                                onValueChange = { v -> config = config.copy(cacheRetentionDays = v.toIntOrNull() ?: 30) },
                                label = { Text("R2 Cache Days") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("admin_voice_cache_days")
                            )
                        }
                    }
                }
            }
        }

        // Indian AI Voice Selection & Preview
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_indian_section")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceAdminSectionTitle("Indian AI Voice Selection")
                Text(
                    text = "Choose the preferred Indian AI voice gender and variant for TTS playback across supported apps.",
                    fontSize = 12.sp,
                    color = VoicePastelColors.InkSecondary,
                    maxLines = 2
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Preferred Voice Gender:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoicePastelColors.InkPrimary,
                        modifier = Modifier.weight(0.4f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MALE" to "Male", "FEMALE" to "Female").forEach { (code, label) ->
                            val selected = config.preferredIndianVoiceGender == code
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = { config = config.copy(preferredIndianVoiceGender = code) },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (selected) VoicePastelColors.LavenderAccent else Color.Transparent
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Voice Variant:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoicePastelColors.InkPrimary,
                        modifier = Modifier.weight(0.4f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("standard" to "Standard", "premium" to "Premium", "neural" to "Neural").forEach { (code, label) ->
                            val selected = config.indianVoiceVariant == code
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = { config = config.copy(indianVoiceVariant = code) },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (selected) VoicePastelColors.LavenderAccent else Color.Transparent
                                )
                            )
                        }
                    }
                }

                AdminVoiceToggleRow(
                    "Enable Voice Preview",
                    config.voicePreviewEnabled
                ) { config = config.copy(voicePreviewEnabled = it) }
            }
        }

        // Word Highlighting Customization
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_highlight_section")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceAdminSectionTitle("Word Highlighting")
                Text(
                    text = "Customize word-highlighting colors and behavior during voice playback.",
                    fontSize = 12.sp,
                    color = VoicePastelColors.InkSecondary,
                    maxLines = 2
                )

                AdminVoiceToggleRow(
                    "Enable Word Highlighting",
                    config.wordHighlightingEnabled
                ) { config = config.copy(wordHighlightingEnabled = it) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Highlight Color:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoicePastelColors.InkPrimary,
                        modifier = Modifier.weight(0.4f)
                    )
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                "#FFB300" to "Amber",
                                "#059669" to "Green",
                                "#2563EB" to "Blue",
                                "#DC2626" to "Red",
                                "#7C3AED" to "Purple",
                                "#D97706" to "Orange"
                            ),
                            key = { it.first }
                        ) { (hex, label) ->
                            val selected = config.wordHighlightColorHex == hex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = com.example.model.parseHexColor(hex, Color(0xFFFFB300)),
                                border = if (selected) BorderStroke(2.dp, Color.White) else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable { config = config.copy(wordHighlightColorHex = hex) }
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Highlight Opacity:",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VoicePastelColors.InkPrimary,
                            modifier = Modifier.weight(0.4f)
                        )
                        Text(
                            text = "${(config.wordHighlightOpacity * 100).toInt()}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.InkSecondary
                        )
                    }
                    androidx.compose.material3.Slider(
                        value = config.wordHighlightOpacity,
                        onValueChange = { config = config.copy(wordHighlightOpacity = it) },
                        valueRange = 0.1f..1.0f,
                        onValueChangeFinished = { },
                        enabled = config.wordHighlightingEnabled
                    )
                }
            }
        }

        // Credential handling notice
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFF8FAFC),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_security_notice")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = VoicePastelColors.SkyAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = "Gemini API credentials are encrypted server-side in Cloudflare Worker Secrets (never stored in app config or client APKs).",
                    fontSize = 12.sp,
                    color = VoicePastelColors.InkSecondary
                )
            }
        }

        Button(
            onClick = {
                isSaving = true
                scope.launch {
                    val res = VoiceLearningManager.saveAdminVoiceConfig(config)
                    isSaving = false
                    if (res.isSuccess) {
                        Toast.makeText(context, "Voice config saved for $targetAppId", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Saved locally; Firestore sync needs Admin login", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.LavenderAccent),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_voice_config")
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isSaving) "Saving…" else "Save Voice Configuration", fontWeight = FontWeight.Bold)
        }

        // Recognition / TTS Error Logs Section
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFFECACA)),
            modifier = Modifier.fillMaxWidth().testTag("admin_voice_logs_section")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = VoicePastelColors.PinkAccent)
                    Text(
                        text = "Voice Recognition & Playback Logs (${errorLogs.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VoicePastelColors.InkPrimary
                    )
                }
                if (errorLogs.isEmpty()) {
                    Text("No recent speech recognition or playback issues logged.", fontSize = 12.sp, color = VoicePastelColors.InkSecondary)
                } else {
                    errorLogs.take(15).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFEF2F2),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${entry.errorType} • ${entry.module} (${entry.languageCode})",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C)
                                )
                                Text(entry.errorMessage, fontSize = 12.sp, color = VoicePastelColors.InkPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceAdminSectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        color = VoicePastelColors.InkPrimary
    )
}

@Composable
private fun AdminVoiceToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = VoicePastelColors.InkPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VoiceStatPill(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(14.dp), color = bg, modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = fg)
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = fg)
        }
    }
}
