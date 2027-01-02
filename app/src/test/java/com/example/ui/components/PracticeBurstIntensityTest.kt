package com.example.ui.components

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeSectionType
import com.example.util.PracticeAppearanceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class PracticeBurstIntensityTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PracticeAppearanceManager.resetToDefault(context)
    }

    @Test
    fun `intensity baseline 50 percent equals 1_0x multiplier and scales strictly by percentage over 50f`() {
        assertEquals(0, PracticeBurstIntensityCalculator.MIN_PERCENTAGE)
        assertEquals(50, PracticeBurstIntensityCalculator.DEFAULT_PERCENTAGE)
        assertEquals(100, PracticeBurstIntensityCalculator.MAX_PERCENTAGE)
        assertEquals(5, PracticeBurstIntensityCalculator.STEP_PERCENTAGE)

        assertEquals(0.0f, PracticeBurstIntensityCalculator.multiplierForPercentage(0), 0.0001f)
        assertEquals(0.5f, PracticeBurstIntensityCalculator.multiplierForPercentage(25), 0.0001f)
        assertEquals(1.0f, PracticeBurstIntensityCalculator.multiplierForPercentage(50), 0.0001f)
        assertEquals(1.2f, PracticeBurstIntensityCalculator.multiplierForPercentage(60), 0.0001f)
        assertEquals(1.5f, PracticeBurstIntensityCalculator.multiplierForPercentage(75), 0.0001f)
        assertEquals(1.8f, PracticeBurstIntensityCalculator.multiplierForPercentage(90), 0.0001f)
        assertEquals(2.0f, PracticeBurstIntensityCalculator.multiplierForPercentage(100), 0.0001f)
    }

    @Test
    fun `snapToStep enforces 5 percent increments within 0 to 100 range`() {
        assertEquals(0, PracticeBurstIntensityCalculator.snapToStep(-10))
        assertEquals(0, PracticeBurstIntensityCalculator.snapToStep(2))
        assertEquals(5, PracticeBurstIntensityCalculator.snapToStep(3))
        assertEquals(50, PracticeBurstIntensityCalculator.snapToStep(48))
        assertEquals(50, PracticeBurstIntensityCalculator.snapToStep(52))
        assertEquals(75, PracticeBurstIntensityCalculator.snapToStep(74))
        assertEquals(100, PracticeBurstIntensityCalculator.snapToStep(105))
    }

    @Test
    fun `particle count size glow and spread respect 50 percent baseline and safe caps`() {
        val baseCount = 36
        assertEquals(0, PracticeBurstIntensityCalculator.scaledParticleCount(baseCount, 0.0f))
        assertEquals(18, PracticeBurstIntensityCalculator.scaledParticleCount(baseCount, 0.5f))
        assertEquals(36, PracticeBurstIntensityCalculator.scaledParticleCount(baseCount, 1.0f))
        assertEquals(72, PracticeBurstIntensityCalculator.scaledParticleCount(baseCount, 2.0f))
        assertEquals(72, PracticeBurstIntensityCalculator.scaledParticleCount(baseCount, 3.0f))

        assertEquals(1.0f, PracticeBurstIntensityCalculator.scaledParticleSizeFactor(1.0f), 0.0001f)
        assertEquals(1.5f, PracticeBurstIntensityCalculator.scaledParticleSizeFactor(2.0f), 0.0001f)
        assertEquals(1.0f, PracticeBurstIntensityCalculator.scaledGlowFactor(1.0f), 0.0001f)
        assertEquals(1.5f, PracticeBurstIntensityCalculator.scaledGlowFactor(2.0f), 0.0001f)
        assertEquals(2.0f, PracticeBurstIntensityCalculator.scaledSpreadFactor(2.0f), 0.0001f)
    }

    @Test
    fun `existing appearance settings default to 50 percent and persist independently per section`() {
        val freshDefault = PracticeAppearanceSettings()
        assertEquals(50, freshDefault.animationIntensity)

        PracticeSectionType.entries.forEach { section ->
            val loadedDefault = PracticeAppearanceManager.getSettingsForSection(context, section)
            assertEquals("Section $section must default to 50% intensity", 50, loadedDefault.animationIntensity)
        }

        val setsCustom = PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS)
            .copy(animationIntensity = 85)
        val mockCustom = PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.MOCK_TESTS)
            .copy(animationIntensity = 30)

        PracticeAppearanceManager.saveSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS, setsCustom)
        PracticeAppearanceManager.saveSettingsForSection(context, PracticeSectionType.MOCK_TESTS, mockCustom)

        assertEquals(85, PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS).animationIntensity)
        assertEquals(30, PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.MOCK_TESTS).animationIntensity)
        assertEquals(50, PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.CURRENT_AFFAIRS).animationIntensity)
        assertTrue(PracticeAppearanceManager.getSettings(context).animationIntensity == 85)
    }
}
