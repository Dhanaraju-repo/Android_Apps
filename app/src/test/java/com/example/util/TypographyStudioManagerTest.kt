package com.example.util

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypographyStudioManagerTest {

    @Test
    fun availableFonts_containsAll14IntegratedFontsWithoutUrdu() {
        val fonts = TypographyStudioManager.availableFonts
        assertEquals("Font Studio must expose strictly the 14 integrated bundled fonts", 14, fonts.size)
        assertEquals("All 14 font IDs must be unique", 14, fonts.map { it.id }.toSet().size)
        assertEquals("All 14 font display names must be unique", 14, fonts.map { it.displayName }.toSet().size)
        assertTrue("Every integrated font must map to a bundled font resource", fonts.all { it.resId != null })
        assertFalse(fonts.any { it.language.equals("Urdu", ignoreCase = true) })
        assertFalse(fonts.any { it.id == "noto_nastaliq_urdu" || it.id == "noto_naskh_arabic" })
    }

    @Test
    fun fontCustomizationCategories_coverAll8RequiredContentCategories() {
        val categories = FontCustomizationCategory.entries
        assertEquals(8, categories.size)
        assertEquals(
            setOf(
                FontCustomizationCategory.SUBJECTS,
                FontCustomizationCategory.UNITS,
                FontCustomizationCategory.TOPICS,
                FontCustomizationCategory.SETS,
                FontCustomizationCategory.SUBTOPICS,
                FontCustomizationCategory.QUESTIONS,
                FontCustomizationCategory.OPTIONS,
                FontCustomizationCategory.EXPLANATIONS
            ),
            categories.toSet()
        )
    }

    @Test
    fun updatingOneCategory_doesNotAffectAnyOtherCategory() {
        val base = TypographyStudioConfig()

        // Customize Subjects only
        val afterSubjects = TypographyStudioManager.withUpdatedCategoryStyle(
            current = base,
            category = FontCustomizationCategory.SUBJECTS
        ) { style ->
            style.copy(
                fontFamily = "Playfair Display",
                fontSizeSp = 21f,
                fontWeight = "Bold",
                isItalic = true,
                letterSpacingSp = 0.6f
            )
        }

        val subjectsCustom = TypographyStudioManager.customizedCategoryStyleOrNull(
            afterSubjects,
            FontCustomizationCategory.SUBJECTS
        )
        assertNotNull(subjectsCustom)
        assertEquals("Playfair Display", subjectsCustom!!.fontFamily)
        assertEquals(21f, subjectsCustom.fontSizeSp, 0.001f)
        assertEquals("Bold", subjectsCustom.fontWeight)
        assertTrue(subjectsCustom.isItalic)
        assertEquals(0.6f, subjectsCustom.letterSpacingSp, 0.001f)

        // All other 7 categories must remain uncustomized
        FontCustomizationCategory.entries
            .filter { it != FontCustomizationCategory.SUBJECTS }
            .forEach { other ->
                assertNull(
                    "Category ${other.displayName} must not be modified when updating Subjects",
                    TypographyStudioManager.customizedCategoryStyleOrNull(afterSubjects, other)
                )
                assertEquals(
                    other.defaultStyle(),
                    TypographyStudioManager.effectiveCategoryStyle(afterSubjects, other)
                )
            }

        // Now independently customize Questions & Explanations
        val afterQuestions = TypographyStudioManager.withUpdatedCategoryStyle(
            current = afterSubjects,
            category = FontCustomizationCategory.QUESTIONS
        ) { it.copy(fontFamily = "Noto Sans Telugu", fontSizeSp = 19f, fontWeight = "SemiBold") }

        val afterExplanations = TypographyStudioManager.withUpdatedCategoryStyle(
            current = afterQuestions,
            category = FontCustomizationCategory.EXPLANATIONS
        ) { it.copy(fontFamily = "Lato", fontSizeSp = 15f, isItalic = true) }

        assertEquals("Playfair Display", TypographyStudioManager.effectiveCategoryStyle(afterExplanations, FontCustomizationCategory.SUBJECTS).fontFamily)
        assertEquals("Noto Sans Telugu", TypographyStudioManager.effectiveCategoryStyle(afterExplanations, FontCustomizationCategory.QUESTIONS).fontFamily)
        assertEquals("Lato", TypographyStudioManager.effectiveCategoryStyle(afterExplanations, FontCustomizationCategory.EXPLANATIONS).fontFamily)
        assertNull(TypographyStudioManager.customizedCategoryStyleOrNull(afterExplanations, FontCustomizationCategory.OPTIONS))
        assertNull(TypographyStudioManager.customizedCategoryStyleOrNull(afterExplanations, FontCustomizationCategory.SETS))
        assertNull(TypographyStudioManager.customizedCategoryStyleOrNull(afterExplanations, FontCustomizationCategory.SUBTOPICS))
    }

    @Test
    fun resettingOneCategory_preservesOtherCustomizedCategories() {
        var config = TypographyStudioConfig()
        config = TypographyStudioManager.withUpdatedCategoryStyle(config, FontCustomizationCategory.SETS) {
            it.copy(fontFamily = "Montserrat", fontSizeSp = 17f)
        }
        config = TypographyStudioManager.withUpdatedCategoryStyle(config, FontCustomizationCategory.SUBTOPICS) {
            it.copy(fontFamily = "Nunito", fontSizeSp = 16f)
        }
        config = TypographyStudioManager.withUpdatedCategoryStyle(config, FontCustomizationCategory.OPTIONS) {
            it.copy(fontFamily = "Open Sans", fontSizeSp = 15f)
        }

        val afterResetSets = TypographyStudioManager.withResetCategoryStyle(config, FontCustomizationCategory.SETS)

        assertNull(TypographyStudioManager.customizedCategoryStyleOrNull(afterResetSets, FontCustomizationCategory.SETS))
        assertFalse(TypographyStudioManager.effectiveCategoryStyle(afterResetSets, FontCustomizationCategory.SETS).isCustomized)

        // Subtopics and Options remain customized
        assertEquals(
            "Nunito",
            TypographyStudioManager.customizedCategoryStyleOrNull(afterResetSets, FontCustomizationCategory.SUBTOPICS)?.fontFamily
        )
        assertEquals(
            "Open Sans",
            TypographyStudioManager.customizedCategoryStyleOrNull(afterResetSets, FontCustomizationCategory.OPTIONS)?.fontFamily
        )
    }

    @Test
    fun categoryStyles_surviveGsonSerializationRoundTrip() {
        var config = TypographyStudioConfig()
        config = TypographyStudioManager.withUpdatedCategoryStyle(config, FontCustomizationCategory.UNITS) {
            it.copy(fontFamily = "Poppins", fontSizeSp = 18f, fontWeight = "Bold", isItalic = false, letterSpacingSp = 0.4f)
        }
        config = TypographyStudioManager.withUpdatedCategoryStyle(config, FontCustomizationCategory.TOPICS) {
            it.copy(fontFamily = "Noto Serif Telugu", fontSizeSp = 16f, fontWeight = "Medium", isItalic = true)
        }

        val gson = Gson()
        val restored = gson.fromJson(gson.toJson(config), TypographyStudioConfig::class.java)

        val units = TypographyStudioManager.customizedCategoryStyleOrNull(restored, FontCustomizationCategory.UNITS)
        val topics = TypographyStudioManager.customizedCategoryStyleOrNull(restored, FontCustomizationCategory.TOPICS)

        assertNotNull(units)
        assertNotNull(topics)
        assertEquals("Poppins", units!!.fontFamily)
        assertEquals(0.4f, units.letterSpacingSp, 0.001f)
        assertEquals("Noto Serif Telugu", topics!!.fontFamily)
        assertTrue(topics.isItalic)
    }
}
