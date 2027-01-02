package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.TargetScopeType
import com.example.util.FirebaseSyncManager

@Composable
fun AdminDynamicThemeTab() {
    val context = LocalContext.current
    val activeApp = SampleData.getActiveApp()
    var config by remember {
        mutableStateOf(SampleData.getDynamicThemeConfigForApp(activeApp.id, includePersonalOverrides = false))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Theme Customization", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        
        // Colors Section
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val setsBgLong = remember(config.setsBgColorHex) {
                        try {
                            val clean = config.setsBgColorHex.removePrefix("#")
                            if (clean.length == 6) 0xFF000000L or clean.toLong(16) else clean.toLong(16)
                        } catch (e: Exception) { 0xFFFFFBEBL }
                    }
                    val setsBorderLong = remember(config.setsBorderColorHex) {
                        try {
                            val clean = config.setsBorderColorHex.removePrefix("#")
                            if (clean.length == 6) 0xFF000000L or clean.toLong(16) else clean.toLong(16)
                        } catch (e: Exception) { 0xFFFCD34DL }
                    }

                    com.example.ui.components.PremiumVisualColorPicker(
                        label = "Sets Background Color",
                        selectedColor = setsBgLong,
                        onColorSelected = { newColor ->
                            val hexStr = String.format("#%06X", newColor and 0xFFFFFF)
                            config = config.copy(setsBgColorHex = hexStr)
                        }
                    )

                    com.example.ui.components.PremiumVisualColorPicker(
                        label = "Sets Border Color",
                        selectedColor = setsBorderLong,
                        onColorSelected = { newColor ->
                            val hexStr = String.format("#%06X", newColor and 0xFFFFFF)
                            config = config.copy(setsBorderColorHex = hexStr)
                        }
                    )
                }
            }
        }
        
        // Save
        item {
            Button(onClick = {
                val updated = config.copy(
                    appId = activeApp.id,
                    targetScope = "CURRENT",
                    selectedAppIds = listOf(activeApp.id)
                )
                FirebaseSyncManager.syncDynamicThemeConfigToFirestore(
                    appId = activeApp.id,
                    config = updated,
                    onSuccess = {
                        SampleData.updateDynamicThemeConfig(
                            updated,
                            TargetScopeType.SINGLE_APP,
                            listOf(activeApp.id)
                        )
                        Toast.makeText(context, "Theme saved & synced!", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { error ->
                        android.util.Log.e("AdminDynamicTheme", "Firebase theme update failed.", error)
                        Toast.makeText(context, "Theme was not saved to Firebase: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Save & Apply Configuration")
            }
        }
    }
}
