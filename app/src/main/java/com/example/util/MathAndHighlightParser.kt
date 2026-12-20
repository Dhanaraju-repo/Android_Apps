package com.example.util

import com.example.model.HighlightRange

sealed class MathElement {
    data class TextSegment(val text: String, val isHighlighted: Boolean = false, val highlightType: String? = null) : MathElement()
    data class Fraction(
        val numerator: MathElement,
        val denominator: MathElement,
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
    data class Power(
        val base: MathElement,
        val exponent: MathElement,
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
    data class Subscript(
        val base: MathElement,
        val sub: MathElement,
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
    data class Root(
        val degree: String? = null,
        val radicand: MathElement,
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
    data class Group(
        val elements: List<MathElement>,
        val openBracket: String = "(",
        val closeBracket: String = ")",
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
    data class ExpressionRow(
        val elements: List<MathElement>,
        val isHighlighted: Boolean = false,
        val highlightType: String? = null
    ) : MathElement()
}

data class ParsedParagraph(
    val elements: List<MathElement>,
    val isBlockEquation: Boolean = false
)

object MathAndHighlightParser {

    private val LATEX_SYMBOL_MAP = mapOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\zeta" to "ζ", "\\eta" to "η", "\\theta" to "θ",
        "\\iota" to "ι", "\\kappa" to "κ", "\\lambda" to "λ", "\\mu" to "μ",
        "\\nu" to "ν", "\\xi" to "ξ", "\\pi" to "π", "\\rho" to "ρ",
        "\\sigma" to "σ", "\\tau" to "τ", "\\upsilon" to "υ", "\\phi" to "φ",
        "\\chi" to "χ", "\\psi" to "ψ", "\\omega" to "ω",
        "\\Gamma" to "Γ", "\\Delta" to "Δ", "\\Theta" to "Θ", "\\Lambda" to "Λ",
        "\\Xi" to "Ξ", "\\Pi" to "Π", "\\Sigma" to "Σ", "\\Upsilon" to "Υ",
        "\\Phi" to "Φ", "\\Psi" to "Ψ", "\\Omega" to "Ω",
        "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\infty" to "∞",
        "\\lim" to "lim", "\\le" to "≤", "\\leq" to "≤", "\\ge" to "≥",
        "\\geq" to "≥", "\\ne" to "≠", "\\neq" to "≠", "\\approx" to "≈",
        "\\equiv" to "≡", "\\times" to "×", "\\div" to "÷", "\\pm" to "±",
        "\\mp" to "∓", "\\cdot" to "·", "\\to" to "→", "\\rightarrow" to "→",
        "\\Rightarrow" to "⇒", "\\leftarrow" to "←", "\\Leftarrow" to "⇐",
        "\\leftrightarrow" to "↔", "\\Leftrightarrow" to "⇔",
        "\\forall" to "∀", "\\exists" to "∃", "\\because" to "∵", "\\therefore" to "∴",
        "\\degree" to "°", "^\\circ" to "°", "\\partial" to "∂", "\\nabla" to "∇",
        "\\cap" to "∩", "\\cup" to "∪", "\\in" to "∈", "\\notin" to "∉",
        "\\subset" to "⊂", "\\subseteq" to "⊆", "\\emptyset" to "∅"
    )

    private val parseCache = android.util.LruCache<String, List<ParsedParagraph>>(256)

    fun parseText(text: String, highlights: List<HighlightRange> = emptyList()): List<ParsedParagraph> {
        if (text.isBlank()) return emptyList()
        if (highlights.isEmpty()) {
            val cached = parseCache.get(text)
            if (cached != null) return cached
        }

        val normalizedText = normalizeLatexAndMath(text)
        val lines = normalizedText.split("\n")
        val resultParagraphs = ArrayList<ParsedParagraph>(lines.size)

        for (line in lines) {
            if (line.trim().isEmpty()) continue

            val isBlock = isLineBlockEquation(line)
            val cleanLine = line.trim()
                .removePrefix("$$").removeSuffix("$$")
                .removePrefix("\\[").removeSuffix("\\]")

            val parsedRow = parseMathAndTextString(cleanLine)
            resultParagraphs.add(ParsedParagraph(elements = parsedRow, isBlockEquation = isBlock))
        }

        if (highlights.isEmpty()) {
            parseCache.put(text, resultParagraphs)
        }
        return resultParagraphs
    }

    fun autoDetectHighlights(text: String): List<HighlightRange> {
        return emptyList()
    }

    private fun isLineBlockEquation(line: String): Boolean {
        val trimmed = line.trim()
        return (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) ||
               (trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4)
    }

    private fun normalizeLatexAndMath(text: String): String {
        if (!text.contains('\\') && !text.contains('$') && !text.contains('^')) {
            return text
        }
        var result = text
        LATEX_SYMBOL_MAP.forEach { (latex, symbol) ->
            if (result.contains(latex)) {
                result = result.replace(latex, symbol)
            }
        }
        result = result.replace("\\\\", "\n")
        result = result.replace("\\quad", "  ").replace("\\qquad", "    ")
        return result
    }

    private fun parseMathAndTextString(text: String): List<MathElement> {
        if (text.isEmpty()) return emptyList()
        val elements = mutableListOf<MathElement>()
        var pos = 0
        val len = text.length

        while (pos < len) {
            val fracPos = text.indexOf("\\frac", pos)
            val sqrtPos = text.indexOf("\\sqrt", pos)
            val hatPos = text.indexOf("^", pos)
            val subPos = text.indexOf("_", pos)

            val candidatePositions = listOf(fracPos, sqrtPos, hatPos, subPos).filter { it != -1 }
            if (candidatePositions.isEmpty()) {
                val chunk = text.substring(pos)
                if (chunk.isNotEmpty()) {
                    elements.addAll(parseInlineTokens(chunk))
                }
                break
            }

            val nextPos = candidatePositions.minOrNull()!!
            if (nextPos > pos) {
                val nonMathChunk = text.substring(pos, nextPos)
                elements.addAll(parseInlineTokens(nonMathChunk))
                pos = nextPos
            }

            when {
                text.startsWith("\\frac", pos) -> {
                    val cmdLength = 5
                    val firstGroup = extractLatexGroup(text, pos + cmdLength)
                    val secondGroup = if (firstGroup != null) extractLatexGroup(text, firstGroup.second + 1) else null

                    if (firstGroup != null && secondGroup != null) {
                        val numElements = parseMathAndTextString(firstGroup.first)
                        val denElements = parseMathAndTextString(secondGroup.first)

                        val numMath = if (numElements.size == 1) numElements.first() else MathElement.ExpressionRow(numElements)
                        val denMath = if (denElements.size == 1) denElements.first() else MathElement.ExpressionRow(denElements)

                        elements.add(MathElement.Fraction(numerator = numMath, denominator = denMath))
                        pos = secondGroup.second + 1
                    } else {
                        elements.add(MathElement.TextSegment("\\frac"))
                        pos += cmdLength
                    }
                }

                text.startsWith("\\sqrt", pos) -> {
                    val group = extractLatexGroup(text, pos + 5)
                    if (group != null) {
                        val radElements = parseMathAndTextString(group.first)
                        val radMath = if (radElements.size == 1) radElements.first() else MathElement.ExpressionRow(radElements)

                        elements.add(MathElement.Root(radicand = radMath))
                        pos = group.second + 1
                    } else {
                        elements.add(MathElement.TextSegment("\\sqrt"))
                        pos += 5
                    }
                }

                text.startsWith("^", pos) -> {
                    val group = extractLatexGroup(text, pos + 1)
                    val expText = group?.first ?: if (pos + 1 < len) text.substring(pos + 1, pos + 2) else ""
                    val endPos = group?.second ?: (pos + 1 + expText.length - 1)

                    val lastElement = elements.removeLastOrNull() ?: MathElement.TextSegment("")
                    val expElements = parseMathAndTextString(expText)
                    val expMath = if (expElements.size == 1) expElements.first() else MathElement.ExpressionRow(expElements)

                    elements.add(MathElement.Power(base = lastElement, exponent = expMath))
                    pos = endPos + 1
                }

                text.startsWith("_", pos) -> {
                    val group = extractLatexGroup(text, pos + 1)
                    val subText = group?.first ?: if (pos + 1 < len) text.substring(pos + 1, pos + 2) else ""
                    val endPos = group?.second ?: (pos + 1 + subText.length - 1)

                    val lastElement = elements.removeLastOrNull() ?: MathElement.TextSegment("")
                    val subElements = parseMathAndTextString(subText)
                    val subMath = if (subElements.size == 1) subElements.first() else MathElement.ExpressionRow(subElements)

                    elements.add(MathElement.Subscript(base = lastElement, sub = subMath))
                    pos = endPos + 1
                }

                else -> {
                    elements.add(MathElement.TextSegment(text[pos].toString()))
                    pos++
                }
            }
        }

        return elements
    }

    private fun extractLatexGroup(text: String, startPos: Int): Pair<String, Int>? {
        if (startPos >= text.length) return null
        var p = startPos
        while (p < text.length && text[p].isWhitespace()) {
            p++
        }
        if (p >= text.length) return null

        if (text[p] == '{') {
            var depth = 1
            val contentStart = p + 1
            p++
            while (p < text.length && depth > 0) {
                if (text[p] == '{') depth++
                else if (text[p] == '}') depth--
                p++
            }
            if (depth == 0) {
                return Pair(text.substring(contentStart, p - 1), p - 1)
            }
        } else {
            return Pair(text[p].toString(), p)
        }
        return null
    }

    private fun parseInlineTokens(chunk: String): List<MathElement> {
        if (chunk.isEmpty()) return emptyList()
        val elements = mutableListOf<MathElement>()
        val tokens = chunk.split(Regex("(?<=\\s)|(?=\\s)"))

        for (token in tokens) {
            if (token.isEmpty()) continue
            if (token.contains("^") || token.contains("_") || token.contains("\\sqrt")) {
                elements.addAll(parseMathAndTextString(token))
            } else {
                elements.add(MathElement.TextSegment(token))
            }
        }
        return elements
    }
}
