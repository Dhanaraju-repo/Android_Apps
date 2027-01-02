package com.example.util

import com.example.db.toDomain
import com.example.db.toEntity
import com.example.model.CardTypeAppearanceConfig
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.resolveGradientCardTitleAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnifiedCardDesignAndFontSizeTest {

    @Test
    fun nameFontSizeSpPersistsIndependentlyAcrossSubjectUnitAndTopic() {
        val topic1 = TopicModel(id = "t1", name = "Indus Valley", nameFontSizeSp = 15f, cardThemeName = "Royal Purple")
        val topic2 = TopicModel(id = "t2", name = "Vedic Period", nameFontSizeSp = 22f, cardThemeName = "Teal Green")
        val unit1 = UnitModel(
            id = "u1",
            name = "Ancient History",
            unitNumber = 1,
            nameFontSizeSp = 19f,
            cardThemeName = "Royal Blue",
            topics = listOf(topic1, topic2)
        )
        val subject = Subject(
            id = "s1",
            appId = "andhra-pradesh-appsc-group-2",
            name = "History",
            nameFontSizeSp = 24f,
            cardThemeName = "Indigo",
            units = listOf(unit1)
        )

        val restored = subject.toEntity().toDomain()
        assertEquals(24f, restored.nameFontSizeSp, 0.01f)
        assertEquals("Indigo", restored.cardThemeName)
        assertEquals(19f, restored.units.first().nameFontSizeSp, 0.01f)
        assertEquals("Royal Blue", restored.units.first().cardThemeName)
        assertEquals(15f, restored.units.first().topics[0].nameFontSizeSp, 0.01f)
        assertEquals(22f, restored.units.first().topics[1].nameFontSizeSp, 0.01f)
        assertEquals("Royal Purple", restored.units.first().topics[0].cardThemeName)
        assertEquals("Teal Green", restored.units.first().topics[1].cardThemeName)
    }

    @Test
    fun defaultsRemainBackwardCompatibleWithZeroFontSize() {
        val legacySubject = Subject(id = "legacy", name = "Legacy Subject")
        val restored = legacySubject.toEntity().toDomain()
        assertEquals(0f, restored.nameFontSizeSp, 0.01f)
    }

    @Test
    fun resolveGradientCardTitleAppearanceStripsExtraBackgroundsWhilePreservingColours() {
        val noisyAppearance = CardTypeAppearanceConfig(
            cardBackgroundColorHex = "#1E40AF",
            fontColorHex = "#FDE68A",
            titleBackgroundEnabled = true,
            titleBackgroundShadowEnabled = true,
            titleBorderEnabled = true,
            textHighlightEnabled = true,
            shadowEnabled = true
        )

        // When image is uploaded: preserves custom font colour while stripping title background/shadow/border
        val imageResult = resolveGradientCardTitleAppearance(
            appearance = noisyAppearance,
            hasUploadedImage = true,
            selectedGradientThemeName = "Royal Blue"
        )
        assertFalse(imageResult.titleBackgroundEnabled)
        assertFalse(imageResult.titleBackgroundShadowEnabled)
        assertFalse(imageResult.titleBorderEnabled)
        assertFalse(imageResult.textHighlightEnabled)
        assertFalse(imageResult.shadowEnabled)
        assertEquals("#1E40AF", imageResult.cardBackgroundColorHex)
        assertEquals("#FDE68A", imageResult.fontColorHex)

        // When gradient theme is selected: crisp white title, zero extra background/shadow layers
        val gradResult = resolveGradientCardTitleAppearance(
            appearance = noisyAppearance,
            hasUploadedImage = false,
            selectedGradientThemeName = "Rose Pink"
        )
        assertFalse(gradResult.titleBackgroundEnabled)
        assertFalse(gradResult.shadowEnabled)
        assertFalse(gradResult.textHighlightEnabled)
        assertEquals("#FFFFFF", gradResult.fontColorHex)
    }
}
