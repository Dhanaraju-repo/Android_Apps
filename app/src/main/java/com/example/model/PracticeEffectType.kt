package com.example.model

/**
 * Seven new, original practice feedback effects.
 */
enum class PracticeEffectType(
    val effectId: String,
    val displayName: String,
    val description: String,
    val emoji: String
) {
    NONE("none", "None", "No animation effect", "🚫"),
    CONFETTI_POP("confetti", "Confetti Pop", "Colorful tumbling particles", "🎉"),
    STAR_BURST("star", "Star Burst", "Radiating golden stars", "⭐"),
    FIREWORKS("fireworks", "Fireworks", "Staged aerial explosions", "🎆"),
    SPARKLE_SHINE("sparkle", "Sparkle Shine", "Twinkling diamond sparkles", "✨"),
    COIN_SHOWER("coins", "Coin Shower", "Gleaming golden coins", "🪙"),
    BIG_CHECK_POP("check", "Big Check Pop", "Green checkmark success", "✅"),
    SHATTER_FLASH("shatter", "Shatter Flash", "Luminous emerald screen flash", "💥");

    companion object {
        val practiceEffects: List<PracticeEffectType>
            get() = listOf(
                CONFETTI_POP,
                STAR_BURST,
                FIREWORKS,
                SPARKLE_SHINE,
                COIN_SHOWER,
                BIG_CHECK_POP,
                SHATTER_FLASH
            )

        fun fromId(id: String?): PracticeEffectType = fromNameOrId(id)

        fun fromNameOrId(value: String?): PracticeEffectType {
            val clean = value?.trim() ?: return CONFETTI_POP
            return entries.find {
                it.effectId.equals(clean, ignoreCase = true) ||
                    it.displayName.equals(clean, ignoreCase = true) ||
                    it.name.equals(clean, ignoreCase = true)
            } ?: CONFETTI_POP
        }
    }
}
