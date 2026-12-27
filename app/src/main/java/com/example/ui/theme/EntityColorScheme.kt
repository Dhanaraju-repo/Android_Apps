package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.util.CdnConfigManager
import kotlin.math.abs

data class EntityColorPalette(
    val border: Color,
    val primary: Color,
    val softBg: Color,
    val badgeBg: Color,
    val ink: Color,
    val gradientStart: Color,
    val gradientEnd: Color
)

data class SolidCardPalette(
    val backgroundColor: Color,
    val secondaryBackgroundColor: Color,
    val titleColor: Color,
    val subtitleColor: Color,
    val accentSurfaceColor: Color
)

/**
 * Unified colour identity for Syllabus & Dashboard entities:
 * - Subjects -> Orange
 * - Units -> Blue
 * - Topics -> Purple
 * - Tests / Sets -> Green
 * - MCQs -> Pink
 */
object EntityColorScheme {
    const val SUBJECTS_BORDER_HEX = "#F97316"
    const val UNITS_BORDER_HEX = "#2563EB"
    const val TOPICS_BORDER_HEX = "#7C3AED"
    const val TESTS_BORDER_HEX = "#16A34A"
    const val MCQS_BORDER_HEX = "#EC4899"

    val Subjects = EntityColorPalette(
        border = Color(0xFFF97316),
        primary = Color(0xFFEA580C),
        softBg = Color(0xFFFFF7ED),
        badgeBg = Color(0xFFEA580C),
        ink = Color(0xFF9A3412),
        gradientStart = Color(0xFFFB923C),
        gradientEnd = Color(0xFFEA580C)
    )

    val Units = EntityColorPalette(
        border = Color(0xFF2563EB),
        primary = Color(0xFF2563EB),
        softBg = Color(0xFFEFF6FF),
        badgeBg = Color(0xFF2563EB),
        ink = Color(0xFF1E40AF),
        gradientStart = Color(0xFF3B82F6),
        gradientEnd = Color(0xFF1D4ED8)
    )

    val Topics = EntityColorPalette(
        border = Color(0xFF7C3AED),
        primary = Color(0xFF7C3AED),
        softBg = Color(0xFFF5F3FF),
        badgeBg = Color(0xFF7C3AED),
        ink = Color(0xFF5B21B6),
        gradientStart = Color(0xFF8B5CF6),
        gradientEnd = Color(0xFF6D28D9)
    )

    val Tests = EntityColorPalette(
        border = Color(0xFF16A34A),
        primary = Color(0xFF16A34A),
        softBg = Color(0xFFF0FDF4),
        badgeBg = Color(0xFF16A34A),
        ink = Color(0xFF166534),
        gradientStart = Color(0xFF22C55E),
        gradientEnd = Color(0xFF15803D)
    )

    val Mcqs = EntityColorPalette(
        border = Color(0xFFEC4899),
        primary = Color(0xFFDB2777),
        softBg = Color(0xFFFDF2F8),
        badgeBg = Color(0xFFDB2777),
        ink = Color(0xFF9D174D),
        gradientStart = Color(0xFFF472B6),
        gradientEnd = Color(0xFFDB2777)
    )

    fun paletteForCategory(category: String): EntityColorPalette = when (category.trim().uppercase()) {
        "SUBJECT", "SUBJECTS" -> Subjects
        "UNIT", "UNITS" -> Units
        "TOPIC", "TOPICS" -> Topics
        "TEST", "TESTS", "SET", "SETS", "PRACTICE_SETS" -> Tests
        "MCQ", "MCQS", "QUESTION", "QUESTIONS", "TOTAL_MCQS" -> Mcqs
        else -> Subjects
    }

    /**
     * Resolves a card border colour, enforcing the canonical Orange / Blue / Purple / Green / Pink
     * identity whenever no intentional custom override was supplied (e.g. legacy gold defaults).
     */
    fun resolveEntityBorderColor(category: String, configuredHex: String?): Color {
        val canonical = paletteForCategory(category).border
        val clean = configuredHex?.trim()?.uppercase().orEmpty()
        if (clean.isBlank() || clean == "#E879F9") {
            return canonical
        }
        return com.example.model.parseHexColor(clean, canonical)
    }

    private val solidPalettes = listOf(
        // Rich Burnt Amber / Terracotta
        SolidCardPalette(
            backgroundColor = Color(0xFF9A3412),
            secondaryBackgroundColor = Color(0xFFC2410C),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFFFEDD5),
            accentSurfaceColor = Color(0xFFFB923C)
        ),
        // Deep Royal Sapphire
        SolidCardPalette(
            backgroundColor = Color(0xFF1E3A8A),
            secondaryBackgroundColor = Color(0xFF1D4ED8),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFDBEAFE),
            accentSurfaceColor = Color(0xFF60A5FA)
        ),
        // Regal Imperial Violet
        SolidCardPalette(
            backgroundColor = Color(0xFF4C1D95),
            secondaryBackgroundColor = Color(0xFF6D28D9),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFEDE9FE),
            accentSurfaceColor = Color(0xFFA78BFA)
        ),
        // Deep Emerald Forest
        SolidCardPalette(
            backgroundColor = Color(0xFF065F46),
            secondaryBackgroundColor = Color(0xFF047857),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFD1FAE5),
            accentSurfaceColor = Color(0xFF34D399)
        ),
        // Rich Magenta Berry
        SolidCardPalette(
            backgroundColor = Color(0xFF831843),
            secondaryBackgroundColor = Color(0xFFBE185D),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFFCE7F3),
            accentSurfaceColor = Color(0xFFF472B6)
        ),
        // Ocean Teal
        SolidCardPalette(
            backgroundColor = Color(0xFF115E59),
            secondaryBackgroundColor = Color(0xFF0F766E),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFCCFBF1),
            accentSurfaceColor = Color(0xFF2DD4BF)
        ),
        // Velvet Indigo
        SolidCardPalette(
            backgroundColor = Color(0xFF312E81),
            secondaryBackgroundColor = Color(0xFF4338CA),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFE0E7FF),
            accentSurfaceColor = Color(0xFF818CF8)
        ),
        // Crimson Garnet
        SolidCardPalette(
            backgroundColor = Color(0xFF881337),
            secondaryBackgroundColor = Color(0xFFBE123C),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFFFE4E6),
            accentSurfaceColor = Color(0xFFFB7185)
        ),
        // Deep Cyan Cobalt
        SolidCardPalette(
            backgroundColor = Color(0xFF164E63),
            secondaryBackgroundColor = Color(0xFF0E7490),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFCFFAFE),
            accentSurfaceColor = Color(0xFF22D3EE)
        ),
        // Royal Plum
        SolidCardPalette(
            backgroundColor = Color(0xFF581C87),
            secondaryBackgroundColor = Color(0xFF7E22CE),
            titleColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFF3E8FF),
            accentSurfaceColor = Color(0xFFC084FC)
        )
    )

    fun uniqueSolidCardPalette(entityId: String, name: String = ""): SolidCardPalette {
        val key = "${entityId.trim()}|${name.trim().lowercase()}"
        val idx = abs(key.hashCode()) % solidPalettes.size
        return solidPalettes[idx]
    }

    /**
     * Premium soft-gradient palette cycle for Topic Cards without uploaded images:
     * Peach, Mint Green, Lavender, Pastel Pink, Sky Blue.
     * Prevents any blank white patches while keeping dark high-contrast typography.
     */
    val pastelTopicPalettes = listOf(
        // Peach
        SolidCardPalette(
            backgroundColor = Color(0xFFFFE5D0),
            secondaryBackgroundColor = Color(0xFFFCCFA8),
            titleColor = Color(0xFF7C2D12),
            subtitleColor = Color(0xFF9A3412),
            accentSurfaceColor = Color(0xFFEA9B66)
        ),
        // Mint Green
        SolidCardPalette(
            backgroundColor = Color(0xFFD6F7E7),
            secondaryBackgroundColor = Color(0xFFA9EDD0),
            titleColor = Color(0xFF065F46),
            subtitleColor = Color(0xFF047857),
            accentSurfaceColor = Color(0xFF34D399)
        ),
        // Lavender
        SolidCardPalette(
            backgroundColor = Color(0xFFEDE7FE),
            secondaryBackgroundColor = Color(0xFFD9CCFC),
            titleColor = Color(0xFF4C1D95),
            subtitleColor = Color(0xFF5B21B6),
            accentSurfaceColor = Color(0xFFA78BFA)
        ),
        // Pastel Pink
        SolidCardPalette(
            backgroundColor = Color(0xFFFDE4F0),
            secondaryBackgroundColor = Color(0xFFF9C8E1),
            titleColor = Color(0xFF831843),
            subtitleColor = Color(0xFF9D174D),
            accentSurfaceColor = Color(0xFFF472B6)
        ),
        // Sky Blue
        SolidCardPalette(
            backgroundColor = Color(0xFFDDF1FE),
            secondaryBackgroundColor = Color(0xFFB7E1FC),
            titleColor = Color(0xFF0C4A6E),
            subtitleColor = Color(0xFF0369A1),
            accentSurfaceColor = Color(0xFF38BDF8)
        )
    )

    fun topicPastelGradientPalette(entityId: String, name: String = ""): SolidCardPalette {
        val key = "${entityId.trim()}|${name.trim().lowercase()}"
        val idx = abs(key.hashCode()) % pastelTopicPalettes.size
        return pastelTopicPalettes[idx]
    }
}

/**
 * Returns true ONLY if an explicit image URL / local upload URI / relative asset path exists.
 * Bundled fallback drawables are NOT considered an admin-uploaded image.
 */
fun hasUploadedImageUrl(imageUrl: String?): Boolean {
    val clean = imageUrl?.trim().orEmpty()
    if (clean.isBlank()) return false
    return clean.startsWith("http://") ||
        clean.startsWith("https://") ||
        clean.startsWith("file://") ||
        clean.startsWith("content://") ||
        clean.startsWith("/") ||
        CdnConfigManager.isRelativeAssetPath(clean)
}
