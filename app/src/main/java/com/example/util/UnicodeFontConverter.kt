package com.example.util

object UnicodeFontConverter {

    enum class FontStyle(val displayName: String, val category: String) {
        NORMAL("Normal (Default)", "Standard"),
        MATHEMATICAL_BOLD("Mathematical Bold", "Mathematical"),
        MATHEMATICAL_ITALIC("Mathematical Italic", "Mathematical"),
        BOLD_ITALIC("Bold Italic", "Mathematical"),
        SANS_SERIF("Sans Serif", "Sans-Serif"),
        SANS_SERIF_BOLD("Sans Serif Bold", "Sans-Serif"),
        SANS_SERIF_ITALIC("Sans Serif Italic", "Sans-Serif"),
        SANS_SERIF_BOLD_ITALIC("Sans Serif Bold Italic", "Sans-Serif"),
        DOUBLE_STRUCK("Double Struck (Blackboard)", "Special"),
        FRAKTUR("Fraktur", "Special"),
        BOLD_FRAKTUR("Bold Fraktur", "Special"),
        SCRIPT("Script (Cursive)", "Decorative"),
        BOLD_SCRIPT("Bold Script", "Decorative"),
        MONOSPACE("Monospace", "Special"),
        CIRCLED("Circled Letters", "Enclosed"),
        SQUARED("Squared Letters", "Enclosed"),
        PARENTHESIZED("Parenthesized", "Enclosed"),
        FULLWIDTH("Fullwidth Characters", "Special"),
        SMALL_CAPS("Small Capitals", "Decorative"),
        SUPERSCRIPT("Superscript", "Advanced"),
        SUBSCRIPT("Subscript", "Advanced"),
        UPSIDE_DOWN("Upside-Down / Flipped", "Fun")
    }

    fun shouldApplyDecorativeFont(text: String): Boolean {
        if (text.isBlank()) return false
        for (i in text.indices) {
            val c = text[i]
            if (c in '\u0C00'..'\u0C7F') return false
        }
        if (text.all { it.isDigit() || it in "+-*/%=.,$₹()[]{}<>^ \t\n" }) return false
        return true
    }

    fun convert(text: String, style: FontStyle): String {
        if (text.isBlank() || style == FontStyle.NORMAL) return text
        
        val sb = StringBuilder()
        for (i in text.indices) {
            val c = text[i]
            val transformed = transformChar(c, style)
            sb.append(transformed)
        }
        
        return if (style == FontStyle.UPSIDE_DOWN) {
            sb.reverse().toString()
        } else {
            sb.toString()
        }
    }

    private fun transformChar(c: Char, style: FontStyle): String {
        val code = c.code
        // Uppercase A-Z: 65 - 90
        if (c in 'A'..'Z') {
            val idx = c - 'A'
            return when (style) {
                FontStyle.MATHEMATICAL_BOLD -> Character.toChars(0x1D400 + idx).concatToString()
                FontStyle.MATHEMATICAL_ITALIC -> Character.toChars(0x1D434 + idx).concatToString()
                FontStyle.BOLD_ITALIC -> Character.toChars(0x1D468 + idx).concatToString()
                FontStyle.SANS_SERIF -> Character.toChars(0x1D5A0 + idx).concatToString()
                FontStyle.SANS_SERIF_BOLD -> Character.toChars(0x1D5D8 + idx).concatToString()
                FontStyle.SANS_SERIF_ITALIC -> Character.toChars(0x1D610 + idx).concatToString()
                FontStyle.SANS_SERIF_BOLD_ITALIC -> Character.toChars(0x1D648 + idx).concatToString()
                FontStyle.DOUBLE_STRUCK -> {
                    val doubleStruckMap = mapOf(
                        'A' to "𝔸", 'B' to "𝔹", 'C' to "ℂ", 'D' to "𝔻", 'E' to "𝔼", 'F' to "𝔽", 'G' to "𝔾",
                        'H' to "ℍ", 'I' to "𝕀", 'J' to "𝕁", 'K' to "𝕂", 'L' to "𝕃", 'M' to "𝕄", 'N' to "ℕ",
                        'O' to "𝕆", 'P' to "ℙ", 'Q' to "ℚ", 'R' to "ℝ", 'S' to "𝕊", 'T' to "𝕋", 'U' to "𝕌",
                        'V' to "𝕍", 'W' to "𝕎", 'X' to "𝕏", 'Y' to "𝕐", 'Z' to "ℤ"
                    )
                    doubleStruckMap[c] ?: c.toString()
                }
                FontStyle.FRAKTUR -> {
                    val frakturMap = mapOf(
                        'A' to "𝔄", 'B' to "𝔅", 'C' to "ℭ", 'D' to "𝔇", 'E' to "𝔈", 'F' to "𝔉", 'G' to "𝔊",
                        'H' to "ℌ", 'I' to "ℑ", 'J' to "𝔍", 'K' to "𝔎", 'L' to "𝔏", 'M' to "𝔐", 'N' to "𝔑",
                        'O' to "𝔒", 'P' to "𝔓", 'Q' to "𝔔", 'R' to "ℜ", 'S' to "𝔖", 'T' to "𝔗", 'U' to "𝔘",
                        'V' to "𝔙", 'W' to "𝔚", 'X' to "𝔛", 'Y' to "𝔜", 'Z' to "ℨ"
                    )
                    frakturMap[c] ?: c.toString()
                }
                FontStyle.BOLD_FRAKTUR -> Character.toChars(0x1D56C + idx).concatToString()
                FontStyle.SCRIPT -> {
                    val scriptMap = mapOf(
                        'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ", 'G' to "𝒢",
                        'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ", 'M' to "ℳ", 'N' to "𝒩",
                        'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ", 'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰",
                        'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳", 'Y' to "𝒴", 'Z' to "𝒵"
                    )
                    scriptMap[c] ?: c.toString()
                }
                FontStyle.BOLD_SCRIPT -> Character.toChars(0x1D4D0 + idx).concatToString()
                FontStyle.MONOSPACE -> Character.toChars(0x1D670 + idx).concatToString()
                FontStyle.CIRCLED -> Character.toChars(0x24B6 + idx).concatToString()
                FontStyle.SQUARED -> Character.toChars(0x1F130 + idx).concatToString()
                FontStyle.PARENTHESIZED -> Character.toChars(0x249C + idx).concatToString()
                FontStyle.FULLWIDTH -> Character.toChars(0xFF21 + idx).concatToString()
                FontStyle.SMALL_CAPS -> {
                    val smallCapsMap = "ᴬᴮᶜᴰᴱ𝙵ƓᴴᴵᴶᴷᴸᴹᴺᴼᴾQᴿˢᵀᵁⱽẆ᙮Ỹᙯ"
                    if (idx < smallCapsMap.length) smallCapsMap[idx].toString() else c.toString()
                }
                FontStyle.SUPERSCRIPT -> {
                    val superMap = mapOf(
                        'A' to "ᴬ", 'B' to "ᴮ", 'C' to "ᶜ", 'D' to "ᴰ", 'E' to "ᴱ", 'F' to "ᶠ", 'G' to "ᴳ",
                        'H' to "ᴴ", 'I' to "ᴵ", 'J' to "ᴶ", 'K' to "ᴷ", 'L' to "ᴸ", 'M' to "ᴹ", 'N' to "ᴺ",
                        'O' to "ᴼ", 'P' to "ᴾ", 'Q' to "ℚ", 'R' to "ᴿ", 'S' to "ˢ", 'T' to "ᵀ", 'U' to "ᵁ",
                        'V' to "ⱽ", 'W' to "ᵂ", 'X' to "ˣ", 'Y' to "ʸ", 'Z' to "ᶻ"
                    )
                    superMap[c] ?: c.toString()
                }
                FontStyle.SUBSCRIPT -> c.toString().lowercase()
                FontStyle.UPSIDE_DOWN -> flipChar(c).toString()
                else -> c.toString()
            }
        }
        // Lowercase a-z: 97 - 122
        else if (c in 'a'..'z') {
            val idx = c - 'a'
            return when (style) {
                FontStyle.MATHEMATICAL_BOLD -> Character.toChars(0x1D41A + idx).concatToString()
                FontStyle.MATHEMATICAL_ITALIC -> Character.toChars(0x1D44E + idx).concatToString()
                FontStyle.BOLD_ITALIC -> Character.toChars(0x1D482 + idx).concatToString()
                FontStyle.SANS_SERIF -> Character.toChars(0x1D5BA + idx).concatToString()
                FontStyle.SANS_SERIF_BOLD -> Character.toChars(0x1D5F2 + idx).concatToString()
                FontStyle.SANS_SERIF_ITALIC -> Character.toChars(0x1D62A + idx).concatToString()
                FontStyle.SANS_SERIF_BOLD_ITALIC -> Character.toChars(0x1D662 + idx).concatToString()
                FontStyle.DOUBLE_STRUCK -> Character.toChars(0x1D552 + idx).concatToString()
                FontStyle.FRAKTUR -> Character.toChars(0x1D51E + idx).concatToString()
                FontStyle.BOLD_FRAKTUR -> Character.toChars(0x1D586 + idx).concatToString()
                FontStyle.SCRIPT -> Character.toChars(0x1D4EA + idx).concatToString()
                FontStyle.BOLD_SCRIPT -> Character.toChars(0x1D4EE + idx).concatToString()
                FontStyle.MONOSPACE -> Character.toChars(0x1D68A + idx).concatToString()
                FontStyle.CIRCLED -> Character.toChars(0x24D0 + idx).concatToString()
                FontStyle.SQUARED -> c.toString()
                FontStyle.PARENTHESIZED -> Character.toChars(0x249C + idx).concatToString()
                FontStyle.FULLWIDTH -> Character.toChars(0xFF41 + idx).concatToString()
                FontStyle.SMALL_CAPS -> c.toString().uppercase()
                FontStyle.SUPERSCRIPT -> c.toString()
                FontStyle.SUBSCRIPT -> {
                    val subMap = mapOf(
                        'a' to "ₐ", 'e' to "ₑ", 'h' to "ₕ", 'i' to "ᵢ", 'j' to "ⱼ", 'k' to "ₖ", 'l' to "ₗ",
                        'm' to "𝔪", 'n' to "ₙ", 'o' to "ₒ", 'p' to "ₚ", 'r' to "ᵣ", 's' to "ₛ", 't' to "ₜ",
                        'u' to "ᵤ", 'v' to "ᵥ", 'x' to "ₓ"
                    )
                    subMap[c] ?: c.toString()
                }
                FontStyle.UPSIDE_DOWN -> flipChar(c).toString()
                else -> c.toString()
            }
        }
        // Numbers 0-9: 48 - 57
        else if (c in '0'..'9') {
            val idx = c - '0'
            return when (style) {
                FontStyle.MATHEMATICAL_BOLD -> Character.toChars(0x1D7CE + idx).concatToString()
                FontStyle.DOUBLE_STRUCK -> Character.toChars(0x1D7D8 + idx).concatToString()
                FontStyle.SANS_SERIF -> Character.toChars(0x1D7E2 + idx).concatToString()
                FontStyle.SANS_SERIF_BOLD -> Character.toChars(0x1D7EC + idx).concatToString()
                FontStyle.MONOSPACE -> Character.toChars(0x1D7F6 + idx).concatToString()
                FontStyle.FULLWIDTH -> Character.toChars(0xFF10 + idx).concatToString()
                FontStyle.CIRCLED -> Character.toChars(0x2460 + idx).concatToString()
                FontStyle.SUPERSCRIPT -> {
                    val supNum = arrayOf("⁰", "¹", "²", "³", "⁴", "⁵", "⁶", "⁷", "⁸", "⁹")
                    supNum[idx]
                }
                FontStyle.SUBSCRIPT -> {
                    val subNum = arrayOf("₀", "₁", "₂", "₃", "₄", "₅", "₆", "₇", "₈", "₉")
                    subNum[idx]
                }
                else -> c.toString()
            }
        }
        return c.toString()
    }

    private fun flipChar(c: Char): Char {
        return when (c) {
            'a' -> 'ɐ'; 'b' -> 'q'; 'c' -> 'ɔ'; 'd' -> 'p'; 'e' -> 'ǝ'; 'f' -> 'ɟ'; 'g' -> 'ƃ'
            'h' -> 'ɥ'; 'i' -> 'ı'; 'j' -> 'ɾ'; 'k' -> 'ʞ'; 'l' -> 'l'; 'm' -> 'ɯ'; 'n' -> 'u'
            'o' -> 'o'; 'p' -> 'd'; 'q' -> 'b'; 'r' -> 'ɹ'; 's' -> 's'; 't' -> 'ʇ'; 'u' -> 'n'
            'v' -> 'ʌ'; 'w' -> 'ʍ'; 'x' -> 'x'; 'y' -> 'ʎ'; 'z' -> 'z'
            'A' -> '∀'; 'C' -> 'Ɔ'; 'E' -> 'Ǝ'; 'F' -> 'Ⅎ'; 'G' -> 'H'
            'H' -> 'H'; 'I' -> 'I'; 'J' -> 'ſ'; 'K' -> 'ʞ'; 'L' -> 'I'; 'M' -> 'W'; 'N' -> 'N'
            'O' -> 'O'; 'P' -> 'd'; 'R' -> 'Ʞ'; 'S' -> 'S'; 'T' -> '⊥'; 'U' -> '∩'
            'V' -> 'Λ'; 'W' -> 'M'; 'X' -> 'X'; 'Y' -> '⅄'; 'Z' -> 'Z'
            '.' -> '˙'; ',' -> ','; '?' -> '¿'; '!' -> '¡'; '"' -> '„'
            else -> c
        }
    }
}
