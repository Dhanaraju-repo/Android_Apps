package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Premium multiple-choice answer-sheet icon featuring four radio-button options and a checkmark.
 * Replaces generic question-mark speech bubbles across dashboards, stat pills, and headers.
 */
@Composable
fun PremiumMcqSheetIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    checkColor: Color = tint,
    description: String? = null
) {
    Canvas(
        modifier = modifier
            .then(
                if (modifier == Modifier) Modifier.size(16.dp) else Modifier
            )
            .semantics {
                if (!description.isNullOrBlank()) {
                    contentDescription = description
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val strokeWidth = (minOf(w, h) * 0.085f).coerceAtLeast(1.2f)

        // 1. Answer sheet outer frame
        val sheetLeft = w * 0.09f
        val sheetTop = h * 0.06f
        val sheetWidth = w * 0.70f
        val sheetHeight = h * 0.86f
        drawRoundRect(
            color = tint,
            topLeft = Offset(sheetLeft, sheetTop),
            size = Size(sheetWidth, sheetHeight),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
            style = Stroke(width = strokeWidth)
        )

        // 2. Four radio-button options + answer bar rows inside the sheet
        val radioCenterX = sheetLeft + sheetWidth * 0.27f
        val lineStartX = sheetLeft + sheetWidth * 0.45f
        val lineEndX = sheetLeft + sheetWidth * 0.84f
        val radioRadius = (minOf(w, h) * 0.068f).coerceAtLeast(1.0f)

        val rowFractions = floatArrayOf(0.24f, 0.43f, 0.62f, 0.81f)
        rowFractions.forEachIndexed { index, frac ->
            val cy = sheetTop + sheetHeight * frac
            if (index == 1) {
                // Selected radio option (outer ring + filled core)
                drawCircle(
                    color = tint,
                    radius = radioRadius * 1.1f,
                    center = Offset(radioCenterX, cy),
                    style = Stroke(width = strokeWidth * 0.85f)
                )
                drawCircle(
                    color = tint,
                    radius = radioRadius * 0.56f,
                    center = Offset(radioCenterX, cy)
                )
            } else {
                // Hollow radio button option
                drawCircle(
                    color = tint,
                    radius = radioRadius,
                    center = Offset(radioCenterX, cy),
                    style = Stroke(width = strokeWidth * 0.82f)
                )
            }

            // Horizontal option text line
            val effectiveLineEnd = if (index == 3) {
                lineStartX + (lineEndX - lineStartX) * 0.62f
            } else {
                lineEndX
            }
            drawLine(
                color = tint.copy(alpha = if (index == 1) 1f else 0.82f),
                start = Offset(lineStartX, cy),
                end = Offset(effectiveLineEnd, cy),
                strokeWidth = strokeWidth * 0.85f,
                cap = StrokeCap.Round
            )
        }

        // 3. Checkmark badge at bottom-right corner
        val badgeCenter = Offset(w * 0.77f, h * 0.76f)
        val badgeRadius = minOf(w, h) * 0.21f
        drawCircle(
            color = checkColor,
            radius = badgeRadius,
            center = badgeCenter
        )
        // Contrast inner check stroke (auto-picks dark or white against checkColor)
        val checkLuminance = (0.299f * checkColor.red + 0.587f * checkColor.green + 0.114f * checkColor.blue)
        val tickColor = if (checkLuminance > 0.65f) Color(0xFFDB2777) else Color.White
        val checkPath = Path().apply {
            moveTo(badgeCenter.x - badgeRadius * 0.45f, badgeCenter.y + badgeRadius * 0.03f)
            lineTo(badgeCenter.x - badgeRadius * 0.10f, badgeCenter.y + badgeRadius * 0.36f)
            lineTo(badgeCenter.x + badgeRadius * 0.48f, badgeCenter.y - badgeRadius * 0.32f)
        }
        drawPath(
            path = checkPath,
            color = tickColor,
            style = Stroke(
                width = (strokeWidth * 1.05f).coerceAtLeast(1.3f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
