package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.ui.screens.voice.VoiceLearningScreen
import com.example.util.FirebaseSyncManager
import com.google.firebase.firestore.SetOptions

/**
 * Dedicated Admin Voice Studio Configuration (Tab 24).
 * Separated from the student-facing [VoiceLearningScreen] while keeping a preview launcher.
 */
@Composable
fun AdminVoiceStudioTab(
    onBack: () -> Unit = {},
    onNavigateToSubscription: () -> Unit = {}
) {
    val context = LocalContext.current
    val activeAppId = SampleData.currentActiveAppId.value
    var showStudentPreview by remember { mutableStateOf(false) }

    var speechRate by remember(activeAppId) { mutableFloatStateOf(1.0f) }
    var pitch by remember(activeAppId) { mutableFloatStateOf(1.0f) }
    var defaultGender by remember(activeAppId) { mutableStateOf("FEMALE") }
    var autoHighlight by remember(activeAppId) { mutableStateOf(true) }
    var enableOfflineCache by remember(activeAppId) { mutableStateOf(true) }
    var saveStatus by remember(activeAppId) { mutableStateOf<String?>(null) }
    var isLoadingConfig by remember(activeAppId) { mutableStateOf(true) }

    LaunchedEffect(activeAppId) {
        isLoadingConfig = true
        try {
            FirebaseSyncManager.firestore
                .collection("app_configurations")
                .document("voice_studio__$activeAppId")
                .get()
                .addOnSuccessListener { snap ->
                    if (snap != null && snap.exists()) {
                        snap.getString("defaultGender")?.takeIf { it.isNotBlank() }?.let { defaultGender = it }
                        snap.getDouble("speechRate")?.toFloat()?.let { speechRate = it.coerceIn(0.7f, 1.5f) }
                        snap.getDouble("pitch")?.toFloat()?.let { pitch = it.coerceIn(0.8f, 1.3f) }
                        snap.getBoolean("autoHighlight")?.let { autoHighlight = it }
                        snap.getBoolean("enableOfflineCache")?.let { enableOfflineCache = it }
                        saveStatus = "Loaded saved cloud config for $activeAppId."
                    } else {
                        saveStatus = "No saved config yet for $activeAppId — showing defaults."
                    }
                    isLoadingConfig = false
                }
                .addOnFailureListener { err ->
                    saveStatus = "Unable to load saved config: ${err.message}"
                    isLoadingConfig = false
                }
        } catch (err: Exception) {
            saveStatus = "Unable to load saved config: ${err.message}"
            isLoadingConfig = false
        }
    }

    if (showStudentPreview) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = Color(0xFFEEF2FF),
                border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Student Voice Learning Preview",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF3730A3)
                    )
                    TextButton(onClick = { showStudentPreview = false }) {
                        Text("Back to Admin Config")
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                VoiceLearningScreen(
                    onBack = { showStudentPreview = false },
                    onNavigateToHome = { showStudentPreview = false },
                    onNavigateToSubscription = onNavigateToSubscription
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFFE0F2FE), Color(0xFFEDE9FE), Color(0xFFFCE7F3))
                        )
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = Color(0xFF3730A3),
                    modifier = Modifier.size(32.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Studio — Admin Configuration",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E1B4B)
                    )
                    Text(
                        text = "Configure voice defaults for $activeAppId without altering student playback state.",
                        fontSize = 12.sp,
                        color = Color(0xFF4338CA)
                    )
                }
                OutlinedButton(onClick = { showStudentPreview = true }) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.5.sp)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFFFFBF4),
            border = BorderStroke(1.dp, Color(0xFFFDE68A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default Voice Profile", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("FEMALE" to "Female Voice", "MALE" to "Male Voice").forEach { (key, label) ->
                        FilterChip(
                            selected = defaultGender == key,
                            onClick = { defaultGender = key },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Text("Speech Rate: ${"%.2f".format(speechRate)}x", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.7f..1.5f)
                Text("Pitch: ${"%.2f".format(pitch)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.8f..1.3f)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Highlight Active Sentence", fontSize = 12.5.sp)
                    Switch(checked = autoHighlight, onCheckedChange = { autoHighlight = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Offline Voice Cache", fontSize = 12.5.sp)
                    Switch(checked = enableOfflineCache, onCheckedChange = { enableOfflineCache = it })
                }

                Button(
                    onClick = {
                        val payload = hashMapOf<String, Any>(
                            "appId" to activeAppId,
                            "defaultGender" to defaultGender,
                            "speechRate" to speechRate.toDouble(),
                            "pitch" to pitch.toDouble(),
                            "autoHighlight" to autoHighlight,
                            "enableOfflineCache" to enableOfflineCache,
                            "updatedAt" to System.currentTimeMillis()
                        )
                        try {
                            FirebaseSyncManager.firestore
                                .collection("app_configurations")
                                .document("voice_studio__$activeAppId")
                                .set(payload, SetOptions.merge())
                                .addOnSuccessListener {
                                    saveStatus = "Saved & synced Voice Studio config for $activeAppId."
                                    Toast.makeText(context, saveStatus, Toast.LENGTH_SHORT).show()
                                }
                                .addOnFailureListener { err ->
                                    saveStatus = "Cloud sync failed: ${err.message}"
                                    Toast.makeText(context, saveStatus, Toast.LENGTH_LONG).show()
                                }
                        } catch (err: Exception) {
                            saveStatus = "Unable to sync: ${err.message}"
                            Toast.makeText(context, saveStatus, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA))
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Sync Voice Settings")
                }
                saveStatus?.let { status ->
                    Text(status, fontSize = 11.5.sp, color = Color(0xFF334155))
                }
            }
        }
    }
}
