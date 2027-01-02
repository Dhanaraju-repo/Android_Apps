package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DynamicThemeColorField
import com.example.model.DynamicThemeConfigModel

@Composable
fun DynamicThemeColorsEditor(
    config: DynamicThemeConfigModel,
    onConfigChanged: (DynamicThemeConfigModel) -> Unit
) {
    // Monthly Current Affairs card appearance is authoritatively managed in Current Affairs → Card Appearance.
    val groupPalettes = listOf(
        Color(0xFFFDECF0) to Color(0xFFF2BFD0), // Blush pink
        Color(0xFFF2EEFC) to Color(0xFFD5C8F2), // Lavender
        Color(0xFFE4F4F0) to Color(0xFFADD9CE), // Soft teal
        Color(0xFFFAF3E6) to Color(0xFFE0D1B8)  // Champagne
    )
    DynamicThemeColorField.entries
        .filterNot { it.group.equals("Monthly Cards", ignoreCase = true) }
        .groupBy { it.group }
        .entries
        .forEachIndexed { index, (group, fields) ->
            val (surfaceCol, borderCol) = groupPalettes[index % groupPalettes.size]
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceCol),
                border = BorderStroke(1.2.dp, borderCol)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(group, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = Color(0xFF1F2937))
                    fields.forEach { field ->
                        val color = com.example.model.parseHexColor(field.read(config), Color(0xFF475569))
                        PremiumVisualColorPicker(
                            label = field.label,
                            selectedColor = color.toArgb().toLong() and 0xFFFFFFFFL,
                            onColorSelected = { argb ->
                                val hex = String.format("#%06X", argb and 0xFFFFFFL)
                                onConfigChanged(field.write(config, hex))
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
}
