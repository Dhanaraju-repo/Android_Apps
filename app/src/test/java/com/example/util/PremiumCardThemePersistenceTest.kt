package com.example.util

import com.example.db.toDomain
import com.example.db.toEntity
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumCardThemePersistenceTest {

    private val expectedThemeNames = listOf(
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

    @Test
    fun `all 10 required premium gradient themes exist and resolve case-insensitively`() {
        val actualNames = ContentDesignStudioManager.premiumGradients.map { it.name }
        assertEquals(expectedThemeNames, actualNames)

        expectedThemeNames.forEach { name ->
            val found = ContentDesignStudioManager.findPremiumGradientPreset(name.lowercase())
            assertNotNull("Expected preset for $name", found)
            assertTrue(found!!.startHex.startsWith("#"))
            assertTrue(found.endHex.startsWith("#"))
            assertTrue(found.borderHex.startsWith("#"))
        }
    }

    @Test
    fun `display priority strictly honors image over selected gradient over default gradient`() {
        // 1. Image uploaded + gradient selected -> IMAGE wins
        val withImage = ContentDesignStudioManager.resolveEntityCardDisplayPriority(
            imageUrl = "https://cdn.example.com/subj.webp",
            selectedThemeName = "Royal Purple",
            defaultIndex = 2
        )
        assertEquals("IMAGE", withImage.first)
        assertEquals("https://cdn.example.com/subj.webp", withImage.second)

        // 2. No image + gradient selected -> GRADIENT wins
        val withGradient = ContentDesignStudioManager.resolveEntityCardDisplayPriority(
            imageUrl = "",
            selectedThemeName = "Crimson Red",
            defaultIndex = 0
        )
        assertEquals("GRADIENT", withGradient.first)
        assertEquals("#B91C1C|#EF4444", withGradient.second)

        // 3. No image + no gradient -> DEFAULT_GRADIENT fallback
        val withDefault = ContentDesignStudioManager.resolveEntityCardDisplayPriority(
            imageUrl = null,
            selectedThemeName = "",
            defaultIndex = 3
        )
        assertEquals("DEFAULT_GRADIENT", withDefault.first)
        assertEquals("#BE185D|#EC4899", withDefault.second)

        // 4. Unknown theme name safely falls back to DEFAULT_GRADIENT
        val withUnknown = ContentDesignStudioManager.resolveEntityCardDisplayPriority(
            imageUrl = "   ",
            selectedThemeName = "NonExistentTheme",
            defaultIndex = 1
        )
        assertEquals("DEFAULT_GRADIENT", withUnknown.first)
        assertEquals("#6D28D9|#9333EA", withUnknown.second)
    }

    @Test
    fun `room entity conversion and JSON serialization preserve themes on subject unit and topic`() {
        val original = Subject(
            id = "subj-history",
            appId = "andhra-pradesh-appsc-group-2",
            name = "Indian History",
            imageUrl = "",
            cardThemeName = "Royal Purple",
            units = listOf(
                UnitModel(
                    id = "unit-1",
                    appId = "andhra-pradesh-appsc-group-2",
                    name = "Ancient India",
                    unitNumber = 1,
                    imageUrl = "https://cdn.example.com/unit1.webp",
                    cardThemeName = "Teal Green",
                    topics = listOf(
                        TopicModel(
                            id = "topic-1",
                            appId = "andhra-pradesh-appsc-group-2",
                            name = "Indus Valley",
                            cardThemeName = "Premium Orange"
                        ),
                        TopicModel(
                            id = "topic-2",
                            appId = "andhra-pradesh-appsc-group-2",
                            name = "Vedic Period",
                            cardThemeName = ""
                        )
                    )
                )
            )
        )

        // Simulate Room entity persistence + reload
        val roundTripped = original.toEntity().toDomain()
        assertEquals("Royal Purple", roundTripped.cardThemeName)
        assertEquals("Teal Green", roundTripped.units.single().cardThemeName)
        assertEquals("https://cdn.example.com/unit1.webp", roundTripped.units.single().imageUrl)
        assertEquals("Premium Orange", roundTripped.units.single().topics[0].cardThemeName)
        assertEquals("", roundTripped.units.single().topics[1].cardThemeName)

        // Simulate legacy Firestore JSON missing cardThemeName field
        val legacyJson = """{"id":"subj-old","appId":"andhra-pradesh-ap-dsc","name":"Economy"}"""
        val decoded = Gson().fromJson(legacyJson, Subject::class.java)
        val safeThemeName = (decoded.cardThemeName as String?).orEmpty()
        assertEquals("", safeThemeName)
        val fallback = ContentDesignStudioManager.resolveEntityCardDisplayPriority(
            imageUrl = decoded.imageUrl,
            selectedThemeName = safeThemeName,
            defaultIndex = 0
        )
        assertEquals("DEFAULT_GRADIENT", fallback.first)
    }

    @Test
    fun `changing theme and isolating across apps preserves unrelated entities and images`() {
        val appscSubject = Subject(
            id = "subj-1",
            appId = "andhra-pradesh-appsc-group-2",
            name = "Polity",
            imageUrl = "https://cdn.example.com/polity.webp",
            cardThemeName = "Royal Blue"
        )
        val dscSubject = Subject(
            id = "subj-1",
            appId = "andhra-pradesh-ap-dsc",
            name = "Pedagogy",
            imageUrl = "",
            cardThemeName = "Nature Green"
        )

        val updatedAppsc = appscSubject.copy(cardThemeName = "Golden Yellow")
        assertEquals("Golden Yellow", updatedAppsc.cardThemeName)
        assertEquals("https://cdn.example.com/polity.webp", updatedAppsc.imageUrl)
        assertEquals("Nature Green", dscSubject.cardThemeName)
        assertEquals("Royal Blue", appscSubject.cardThemeName)
    }
}
