package com.example.util

import com.example.data.SampleData
import com.example.model.AppTenantModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.example.AppApplication::class)
class UniversalCurrentAffairsDistributionTest {

    @Test
    fun `selected app distribution requires a complete matching medium translation`() {
        val previousApps = SampleData.appsListState.toList()
        try {
            val englishApp = AppTenantModel(
                id = "ca-test-en",
                name = "Current Affairs English",
                shortName = "CA-EN",
                category = "Test",
                examName = "Test",
                medium = "English",
                languageCode = "en"
            )
            val teluguApp = englishApp.copy(
                id = "ca-test-te",
                name = "Current Affairs Telugu",
                shortName = "CA-TE",
                medium = "Telugu",
                languageCode = "te"
            )
            SampleData.appsListState.clear()
            SampleData.appsListState.addAll(listOf(englishApp, teluguApp))

            val englishTranslation = UniversalCurrentAffairsManager.UniversalQuestionTranslation(
                bcp47Code = "en-IN",
                question = "Which answer is correct?",
                options = mapOf("A" to "One", "B" to "Two", "C" to "Three", "D" to "Four"),
                explanation = "The first answer is correct."
            )
            val compilation = UniversalCurrentAffairsManager.UniversalMonthlyCompilation(
                id = "ca-test-October-2026",
                month = "October",
                year = 2026,
                title = "October 2026 Current Affairs",
                supportedLanguages = listOf("en-IN"),
                questions = listOf(
                    UniversalCurrentAffairsManager.UniversalCurrentAffairsQuestion(
                        id = "CA-001",
                        category = "General",
                        correctOption = "A",
                        translations = mapOf("en-IN" to englishTranslation)
                    )
                ),
                mappedAppIds = listOf(englishApp.id, teluguApp.id)
            )

            assertTrue(
                UniversalCurrentAffairsManager.validateTranslationsForApps(
                    compilation,
                    listOf(englishApp.id)
                ).isEmpty()
            )
            val missingTelugu = UniversalCurrentAffairsManager.validateTranslationsForApps(
                compilation,
                listOf(teluguApp.id)
            )
            assertEquals(1, missingTelugu.size)
            assertTrue(missingTelugu.single().contains("te-IN"))
        } finally {
            SampleData.appsListState.clear()
            SampleData.appsListState.addAll(previousApps)
        }
    }
}
