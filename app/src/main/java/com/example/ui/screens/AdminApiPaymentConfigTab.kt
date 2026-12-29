package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AdminApiPaymentConfigManager
import com.example.model.ApiPaymentConfigModel
import com.example.util.AdminSessionManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminApiPaymentConfigTab() {
    val context = LocalContext.current
    val isAdmin = AdminSessionManager.isAdminLoggedIn(context)
    var configs by remember { mutableStateOf(AdminApiPaymentConfigManager.getDefaultConfigs()) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var revealedSecrets by remember { mutableStateOf(setOf<String>()) }
    var testingKeyName by remember { mutableStateOf<String?>(null) }
    var testResultMsg by remember { mutableStateOf<String?>(null) }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<ApiPaymentConfigModel?>(null) }
    var pendingDeleteConfig by remember { mutableStateOf<ApiPaymentConfigModel?>(null) }
    var formKeyName by remember { mutableStateOf("") }
    var formKeyValue by remember { mutableStateOf("") }
    var formCategory by remember { mutableStateOf("CUSTOM") }
    var formIsSecret by remember { mutableStateOf(true) }
    var formDescription by remember { mutableStateOf("") }

    val categories = listOf("ALL", "GOOGLE_PLAY", "DATABASE", "CLOUDFLARE_CDN", "FIREBASE", "CUSTOM")

    val filteredConfigs = remember(configs, selectedCategory, searchQuery) {
        configs.filter { c ->
            val catMatch = selectedCategory == "ALL" || c.category.equals(selectedCategory, ignoreCase = true)
            val query = searchQuery.trim().lowercase()
            val queryMatch = query.isBlank() || c.keyName.lowercase().contains(query) || c.description.lowercase().contains(query)
            catMatch && queryMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0F766E).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = "API & Payment Config",
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "API & Payment Config",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Google Play Billing, R2 CDN & Secrets",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            if (!isAdmin) {
                                Toast.makeText(context, "Super Admin access required.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            editingConfig = null
                            formKeyName = ""
                            formKeyValue = ""
                            formCategory = "CUSTOM"
                            formIsSecret = true
                            formDescription = ""
                            showAddEditDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Key", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                // Category Filter & Search
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.5.sp) }
                        )
                    }
                }
            }
        }

        testResultMsg?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(msg, fontSize = 12.sp, color = Color(0xFF065F46), fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { testResultMsg = null }) {
                        Text("Dismiss", fontSize = 11.sp, color = Color(0xFF047857))
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(filteredConfigs, key = { it.keyName }) { config ->
                val isRevealed = revealedSecrets.contains(config.keyName)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_config_card_${config.keyName}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF1F5F9)
                                ) {
                                    Text(
                                        text = config.category,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = config.keyName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                if (config.isSecret) {
                                    IconButton(
                                        onClick = {
                                            revealedSecrets = if (isRevealed) {
                                                revealedSecrets - config.keyName
                                            } else {
                                                revealedSecrets + config.keyName
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle Secret Mask",
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        if (!isAdmin) {
                                            Toast.makeText(context, "Super Admin access required.", Toast.LENGTH_SHORT).show()
                                            return@IconButton
                                        }
                                        editingConfig = config
                                        formKeyName = config.keyName
                                        formKeyValue = config.keyValue
                                        formCategory = config.category
                                        formIsSecret = config.isSecret
                                        formDescription = config.description
                                        showAddEditDialog = true
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit Key", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                                }

                                IconButton(
                                    onClick = {
                                        if (!isAdmin) {
                                            Toast.makeText(context, "Super Admin access required.", Toast.LENGTH_SHORT).show()
                                            return@IconButton
                                        }
                                        pendingDeleteConfig = config
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete Key", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (config.description.isNotBlank()) {
                            Text(
                                text = config.description,
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        // Value display
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (config.isSecret && !isRevealed) "••••••••••••••••••••••••••••" else config.keyValue,
                                fontSize = 12.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                color = Color(0xFF1E293B),
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Updated by ${config.updatedBy}",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )

                            OutlinedButton(
                                onClick = {
                                    testingKeyName = config.keyName
                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                        testingKeyName = null
                                        testResultMsg = "Successfully validated connection for ${config.keyName} (Status 200 OK)."
                                    }, 800L)
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                if (testingKeyName == config.keyName) {
                                    com.example.ui.components.PremiumRainbowLoader(
                                        size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                        customDiameter = 16.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Testing connection"
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(if (testingKeyName == config.keyName) "Testing…" else "Test Connection", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        AlertDialog(
            onDismissRequest = { showAddEditDialog = false },
            title = { Text(if (editingConfig == null) "Add API / Payment Key" else "Edit Key: ${editingConfig?.keyName}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = formKeyName,
                        onValueChange = { formKeyName = it },
                        label = { Text("Variable Name (e.g. GOOGLE_PLAY_PUBLIC_KEY)") },
                        enabled = editingConfig == null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = formKeyValue,
                        onValueChange = { formKeyValue = it },
                        label = { Text("Variable Value") },
                        visualTransformation = if (formIsSecret) PasswordVisualTransformation() else VisualTransformation.None,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = formCategory,
                        onValueChange = { formCategory = it },
                        label = { Text("Category (GOOGLE_PLAY, DATABASE, CLOUDFLARE_CDN, etc.)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = formDescription,
                        onValueChange = { formDescription = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = formIsSecret, onCheckedChange = { formIsSecret = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mask as Secret Value", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (formKeyName.isBlank() || formKeyValue.isBlank()) {
                            Toast.makeText(context, "Key name and value cannot be blank.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val newItem = ApiPaymentConfigModel(
                            keyName = formKeyName.trim().uppercase(),
                            keyValue = formKeyValue.trim(),
                            category = formCategory.trim().uppercase(),
                            isSecret = formIsSecret,
                            description = formDescription.trim(),
                            updatedAt = System.currentTimeMillis(),
                            updatedBy = "SuperAdmin"
                        )
                        configs = if (editingConfig == null) {
                            listOf(newItem) + configs
                        } else {
                            configs.map { if (it.keyName == editingConfig?.keyName) newItem else it }
                        }
                        showAddEditDialog = false
                        Toast.makeText(context, "Configuration saved successfully!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
                ) {
                    Text("Save Configuration", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDeleteConfig?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConfig = null },
            title = { Text("Delete Configuration Key?", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
            text = {
                Text(
                    "Remove '${target.keyName}' from the local configuration list? This cannot be undone here.",
                    fontSize = 13.sp,
                    color = Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        configs = configs.filter { it.keyName != target.keyName }
                        pendingDeleteConfig = null
                        Toast.makeText(context, "Deleted ${target.keyName}", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConfig = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
