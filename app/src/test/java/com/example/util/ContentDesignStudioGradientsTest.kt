package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentDesignStudioGradientsTest {

    @Test
    fun exposesAllTenRequiredPremiumGradients() {
        val expected = listOf(
            "Royal Blue",
            "Royal Purple",
            "Teal Green",
            "Rose Pink",
            "Nature Green",
            "Sky Blue",
            "Indigo",
            "Premium Orange",
            "Golden Yellow",
            "Crimson Red"
        )
        val actual = ContentDesignStudioManager.premiumGradients.map { it.name }
        assertEquals(expected, actual)
        expected.forEach { name ->
            val theme = ContentDesignStudioManager.preset(name)
            assertEquals(name, theme.themeName)
            assertEquals("#FDF2F8", theme.screenBackgroundHex)
            assertTrue(theme.titleBackgroundHex.startsWith("#"))
            assertTrue(theme.sectionBackgroundHex.startsWith("#"))
        }
    }

    @Test
    fun enforcesCardBackgroundDisplayPriority() {
        val img = ContentDesignStudioManager.resolveCardBackgroundPriority(
            imageUrl = "https://cdn.example.com/subj.jpg",
            selectedGradientStartHex = "#1D4ED8",
            selectedGradientEndHex = "#3B82F6",
            defaultIndex = 0
        )
        assertEquals("IMAGE", img.first)

        val selected = ContentDesignStudioManager.resolveCardBackgroundPriority(
            imageUrl = "",
            selectedGradientStartHex = "#6D28D9",
            selectedGradientEndHex = "#9333EA",
            defaultIndex = 0
        )
        assertEquals("GRADIENT", selected.first)
        assertEquals("#6D28D9|#9333EA", selected.second)

        val fallback = ContentDesignStudioManager.resolveCardBackgroundPriority(
            imageUrl = null,
            selectedGradientStartHex = null,
            selectedGradientEndHex = null,
            defaultIndex = 2
        )
        assertEquals("DEFAULT_GRADIENT", fallback.first)
        assertEquals("#0F766E|#14B8A6", fallback.second)
    }
}
