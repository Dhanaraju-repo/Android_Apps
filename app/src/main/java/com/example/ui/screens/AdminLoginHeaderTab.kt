package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.LoginHeaderConfigModel
import com.example.model.TargetScopeType

@Composable
fun AdminLoginHeaderTab() {
    val activeApp = SampleData.getActiveApp()
    var config by remember { mutableStateOf(SampleData.getLoginHeaderConfigForApp(activeApp.id)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Header Customization", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        
        // Slogan
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Slogan", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = config.sloganText, onValueChange = { config = config.copy(sloganText = it) }, label = { Text("Slogan Text") }, modifier = Modifier.fillMaxWidth())
                    // Simplified color/styling inputs
                }
            }
        }
        
        // Header Card
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Header Card", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = config.cardTitle, onValueChange = { config = config.copy(cardTitle = it) }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = config.cardSubtitle, onValueChange = { config = config.copy(cardSubtitle = it) }, label = { Text("Subtitle") }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // Save
        item {
            Button(onClick = {
                SampleData.updateLoginHeaderConfig(config, TargetScopeType.SINGLE_APP, listOf(activeApp.id))
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Save Configuration")
            }
        }
    }
}
