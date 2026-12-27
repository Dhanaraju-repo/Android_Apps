package com.example

import com.example.data.SampleData
import com.example.model.CardTypeAppearanceConfig
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.resolveTopicCardTitleAppearance
import com.example.ui.components.shouldUseTopicPastelGradient
import com.example.ui.theme.EntityColorScheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVisibilityAndTopicGradientTest {

    private val testSubjectId = "test_vis_subj_001"
    private val testUnitId = "test_vis_unit_001"
    private val testTopicAId = "test_vis_topic_a"
    private val testTopicBId = "test_vis_topic_b"
    private val testAppId = "appsc-group2"

    @After
    fun tearDown() {
        SampleData.subjectsState.removeAll { it.id == testSubjectId }
    }

    @Test
    fun entityModels_defaultToShowingNameOnHomeCard() {
        val topic = TopicModel(id = "t1", appId = testAppId, name = "Indus Valley")
        val unit = UnitModel(id = "u1", appId = testAppId, name = "Ancient History", topics = listOf(topic))
        val subject = Subject(id = "s1", appId = testAppId, name = "Indian History", category = "prelims", imageUrl = "", units = listOf(unit))

        assertTrue(subject.showNameOnHomeCard)
        assertTrue(unit.showNameOnHomeCard)
        assertTrue(topic.showNameOnHomeCard)
    }

    @Test
    fun updateNameVisibility_togglesIndependentlyAndPreservesNamesForStatsAndMockTests() {
        val topicA = TopicModel(id = testTopicAId, appId = testAppId, name = "Mauryan Empire")
        val topicB = TopicModel(id = testTopicBId, appId = testAppId, name = "Gupta Period")
        val unit = UnitModel(
            id = testUnitId,
            appId = testAppId,
            name = "Ancient India",
            topics = listOf(topicA, topicB)
        )
        val subject = Subject(
            id = testSubjectId,
            appId = testAppId,
            name = "Indian History",
            category = "prelims",
            imageUrl = "",
            units = listOf(unit)
        )
        SampleData.subjectsState.add(subject)

        // Hide only Topic A name on Home screen cards
        SampleData.updateTopicNameVisibility(testSubjectId, testUnitId, testTopicAId, false)
        var current = SampleData.subjectsState.first { it.id == testSubjectId }
        assertTrue(current.showNameOnHomeCard)
        assertTrue(current.units.first().showNameOnHomeCard)
        assertFalse(current.units.first().topics.first { it.id == testTopicAId }.showNameOnHomeCard)
        assertTrue(current.units.first().topics.first { it.id == testTopicBId }.showNameOnHomeCard)
        // Names remain intact for Statistics & Mock Tests
        assertEquals("Mauryan Empire", current.units.first().topics.first { it.id == testTopicAId }.name)

        // Hide Unit name independently
        SampleData.updateUnitNameVisibility(testSubjectId, testUnitId, false)
        current = SampleData.subjectsState.first { it.id == testSubjectId }
        assertTrue(current.showNameOnHomeCard)
        assertFalse(current.units.first().showNameOnHomeCard)
        assertEquals("Ancient India", current.units.first().name)

        // Hide Subject name independently
        SampleData.updateSubjectNameVisibility(testSubjectId, false)
        current = SampleData.subjectsState.first { it.id == testSubjectId }
        assertFalse(current.showNameOnHomeCard)
        assertEquals("Indian History", current.name)

        // Re-enable Topic A without touching Unit or Subject
        SampleData.updateTopicNameVisibility(testSubjectId, testUnitId, testTopicAId, true)
        current = SampleData.subjectsState.first { it.id == testSubjectId }
        assertFalse(current.showNameOnHomeCard)
        assertFalse(current.units.first().showNameOnHomeCard)
        assertTrue(current.units.first().topics.first { it.id == testTopicAId }.showNameOnHomeCard)
    }

    @Test
    fun topicPastelGradientPalettes_coverFiveSoftNonWhiteGradients() {
        val palettes = EntityColorScheme.pastelTopicPalettes
        assertEquals(5, palettes.size)
        palettes.forEach { palette ->
            // Neither gradient stop should be pure white
            assertFalse(
                palette.backgroundColor.red > 0.999f &&
                    palette.backgroundColor.green > 0.999f &&
                    palette.backgroundColor.blue > 0.999f
            )
            assertNotEquals(palette.backgroundColor, palette.secondaryBackgroundColor)
            // Title ink must remain dark for legibility on pastel background
            val luminance = 0.299f * palette.titleColor.red +
                0.587f * palette.titleColor.green +
                0.114f * palette.titleColor.blue
            assertTrue("Expected dark readable ink on pastel topic card", luminance < 0.45f)
        }

        val first = EntityColorScheme.topicPastelGradientPalette("topic_1", "Polity")
        val second = EntityColorScheme.topicPastelGradientPalette("topic_1", "Polity")
        assertEquals(first, second)
        assertTrue(palettes.contains(first))
    }

    @Test
    fun shouldUseTopicPastelGradient_appliesToBlankWhiteAndDefaultTopicCardsOnly() {
        val defaultCfg = CardTypeAppearanceConfig()
        val whiteCfg = CardTypeAppearanceConfig(cardBackgroundColorHex = "#FFFFFF", useCustomBackground = true)
        val blankCfg = CardTypeAppearanceConfig(cardBackgroundColorHex = "")
        val customDarkCfg = CardTypeAppearanceConfig(
            cardBackgroundColorHex = "#1E3A8A",
            useCustomBackground = true
        )
        val bgImageCfg = CardTypeAppearanceConfig(backgroundImageUrl = "https://cdn.example.com/topic.png")

        assertTrue(shouldUseTopicPastelGradient(null, "TOPIC"))
        assertTrue(shouldUseTopicPastelGradient(defaultCfg, "TOPIC"))
        assertTrue(shouldUseTopicPastelGradient(whiteCfg, "TOPICS"))
        assertTrue(shouldUseTopicPastelGradient(blankCfg, "topic"))

        assertFalse(shouldUseTopicPastelGradient(customDarkCfg, "TOPIC"))
        assertFalse(shouldUseTopicPastelGradient(bgImageCfg, "TOPIC"))
        assertFalse(shouldUseTopicPastelGradient(defaultCfg, "SUBJECT"))
        assertFalse(shouldUseTopicPastelGradient(defaultCfg, "UNIT"))
    }

    @Test
    fun resolveTopicCardTitleAppearance_disablesWhiteBackgroundAndShadowForPastelCards() {
        val defaultCfg = CardTypeAppearanceConfig(
            fontColorHex = "#FFFFFF",
            titleBackgroundEnabled = true,
            shadowEnabled = true
        )
        val resolved = resolveTopicCardTitleAppearance(defaultCfg, "topic_42", "Indian Economy")
        assertFalse(resolved.titleBackgroundEnabled)
        assertFalse(resolved.shadowEnabled)
        assertNotEquals("#FFFFFF", resolved.fontColorHex.uppercase())
        assertTrue(resolved.fontColorHex.startsWith("#"))
    }
}
