package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.HighlightLocation
import com.example.model.HighlightRange
import com.example.model.QuestionHighlightConfig
import com.example.ui.theme.applyLanguageTypography
import com.example.util.MathAndHighlightParser
import com.example.util.MathElement

@Composable
fun MathAndHighlightText(
    text: String,
    highlights: List<HighlightRange> = emptyList(),
    location: HighlightLocation = HighlightLocation.OTHER,
    highlightConfig: QuestionHighlightConfig = QuestionHighlightConfig(),
    fontSize: TextUnit = 16.sp,
    fontFamily: FontFamily = FontFamily.Default,
    fontWeight: FontWeight = FontWeight.Normal,
    fontStyle: FontStyle = FontStyle.Normal,
    letterSpacing: TextUnit = 0.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    languageCode: String? = null,
    preferCompactUi: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return

    val parsedParagraphs = remember(text) {
        MathAndHighlightParser.parseText(text)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        parsedParagraphs.forEach { paragraph ->
            if (paragraph.isBlockEquation) {
                // Render as centered/left block equation card
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = color.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .wrapContentWidth(Alignment.CenterHorizontally),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RenderMathElementList(
                            elements = paragraph.elements,
                            fontSize = (fontSize.value * 1.05f).sp,
                            fontFamily = fontFamily,
                            color = color
                        )
                    }
                }
            } else {
                // Inline text + math elements row
                RenderFlowMathRow(
                    elements = paragraph.elements,
                    fontSize = fontSize,
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    letterSpacing = letterSpacing,
                    color = color,
                    languageCode = languageCode,
                    preferCompactUi = preferCompactUi
                )
            }
        }
    }
}

@Composable
private fun RenderFlowMathRow(
    elements: List<MathElement>,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    fontStyle: FontStyle = FontStyle.Normal,
    letterSpacing: TextUnit = 0.sp,
    color: Color,
    languageCode: String? = null,
    preferCompactUi: Boolean = false
) {
    val allTextSegments = remember(elements) {
        elements.isNotEmpty() && elements.all { it is MathElement.TextSegment }
    }
    val effectiveLang = languageCode

    if (allTextSegments) {
        val fullText = remember(elements) {
            elements.joinToString("") { (it as MathElement.TextSegment).text }
        }
        val baseStyle = TextStyle(
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            color = color,
            lineHeight = (fontSize.value * 1.50f).sp,
            letterSpacing = letterSpacing,
            platformStyle = PlatformTextStyle(includeFontPadding = true)
        )
        val styled = applyLanguageTypography(
            base = baseStyle,
            languageCode = effectiveLang,
            preferCompactUi = preferCompactUi
        )

        Text(
            text = fullText,
            style = styled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 1.dp)
        )
    } else {
        // Flow layout for paragraphs containing inline math structures (fractions, powers, roots)
        OptFlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            elements.forEach { element ->
                RenderMathElement(
                    element = element,
                    fontSize = fontSize,
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    letterSpacing = letterSpacing,
                    color = color,
                    languageCode = effectiveLang,
                    preferCompactUi = preferCompactUi
                )
            }
        }
    }
}

@Composable
private fun RenderMathElementList(
    elements: List<MathElement>,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        elements.forEach { element ->
            RenderMathElement(
                element = element,
                fontSize = fontSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}

@Composable
private fun RenderMathElement(
    element: MathElement,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    fontStyle: FontStyle = FontStyle.Normal,
    letterSpacing: TextUnit = 0.sp,
    color: Color,
    languageCode: String? = null,
    preferCompactUi: Boolean = false
) {
    when (element) {
        is MathElement.TextSegment -> {
            val baseStyle = TextStyle(
                fontSize = fontSize,
                fontFamily = fontFamily,
                fontWeight = fontWeight,
                fontStyle = fontStyle,
                color = color,
                lineHeight = (fontSize.value * 1.50f).sp,
                letterSpacing = letterSpacing,
                platformStyle = PlatformTextStyle(includeFontPadding = true)
            )
            val styled = applyLanguageTypography(
                base = baseStyle,
                languageCode = languageCode,
                preferCompactUi = preferCompactUi
            )
            Text(
                text = element.text,
                style = styled,
                modifier = Modifier.padding(vertical = 1.dp)
            )
        }

        is MathElement.Fraction -> {
            MathFractionView(
                numerator = element.numerator,
                denominator = element.denominator,
                fontSize = fontSize,
                fontFamily = fontFamily,
                color = color
            )
        }

        is MathElement.Power -> {
            MathPowerView(
                base = element.base,
                exponent = element.exponent,
                fontSize = fontSize,
                fontFamily = fontFamily,
                color = color
            )
        }

        is MathElement.Subscript -> {
            MathSubscriptView(
                base = element.base,
                sub = element.sub,
                fontSize = fontSize,
                fontFamily = fontFamily,
                color = color
            )
        }

        is MathElement.Root -> {
            MathRootView(
                radicand = element.radicand,
                fontSize = fontSize,
                fontFamily = fontFamily,
                color = color
            )
        }

        is MathElement.Group -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = element.openBracket,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                element.elements.forEach { child ->
                    RenderMathElement(
                        element = child,
                        fontSize = fontSize,
                        fontFamily = fontFamily,
                        fontWeight = fontWeight,
                        color = color
                    )
                }
                Text(
                    text = element.closeBracket,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            }
        }

        is MathElement.ExpressionRow -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                element.elements.forEach { child ->
                    RenderMathElement(
                        element = child,
                        fontSize = fontSize,
                        fontFamily = fontFamily,
                        fontWeight = fontWeight,
                        color = color
                    )
                }
            }
        }
    }
}

@Composable
fun MathFractionView(
    numerator: MathElement,
    denominator: MathElement,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    color: Color
) {
    val reducedSize = (fontSize.value * 0.88f).sp
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.Transparent,
        modifier = Modifier.padding(horizontal = 2.5.dp, vertical = 1.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .padding(horizontal = 4.dp, vertical = 1.5.dp)
        ) {
            RenderMathElement(
                element = numerator,
                fontSize = reducedSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 1.dp)
                    .height(1.5.dp)
                    .background(color.copy(alpha = 0.9f), RoundedCornerShape(1.dp))
            )
            RenderMathElement(
                element = denominator,
                fontSize = reducedSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun MathPowerView(
    base: MathElement,
    exponent: MathElement,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    color: Color
) {
    val expSize = (fontSize.value * 0.72f).sp
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.padding(horizontal = 1.dp)
    ) {
        RenderMathElement(
            element = base,
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            color = color
        )
        Box(
            modifier = Modifier.offset(y = (- (fontSize.value * 0.38f)).dp)
        ) {
            RenderMathElement(
                element = exponent,
                fontSize = expSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun MathSubscriptView(
    base: MathElement,
    sub: MathElement,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    color: Color
) {
    val subSize = (fontSize.value * 0.72f).sp
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.padding(horizontal = 1.dp)
    ) {
        RenderMathElement(
            element = base,
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            color = color
        )
        Box(
            modifier = Modifier.offset(y = (fontSize.value * 0.22f).dp)
        ) {
            RenderMathElement(
                element = sub,
                fontSize = subSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun MathRootView(
    radicand: MathElement,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Text(
            text = "√",
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Box(
            modifier = Modifier
                .drawBehind {
                    drawLine(
                        color = color,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
                .padding(top = 2.dp, start = 2.dp, end = 2.dp)
        ) {
            RenderMathElement(
                element = radicand,
                fontSize = fontSize,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                color = color
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptFlowRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable () -> Unit
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = Arrangement.Center
    ) {
        content()
    }
}
