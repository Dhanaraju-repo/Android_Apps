package com.example.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EducationalTranslationEngineScriptPurityTest {

    @Test
    fun acceptsExpectedScriptForAllSupportedIndicLanguages() {
        val samples = mapOf(
            "te" to "భారత రాజ్యాంగం ఎప్పుడు అమలులోకి వచ్చింది?",
            "ta" to "இந்திய அரசியலமைப்பு எப்போது நடைமுறைக்கு வந்தது?",
            "kn" to "ಭಾರತದ ಸಂವಿಧಾನವು ಯಾವಾಗ ಜಾರಿಗೆ ಬಂದಿತು?",
            "ml" to "ഇന്ത്യൻ ഭരണഘടന എപ്പോഴാണ് നിലവിൽ വന്നത്?",
            "hi" to "भारत का संविधान कब लागू हुआ था?",
            "mr" to "भारताचे संविधान केव्हा लागू झाले?",
            "bn" to "ভারতের সংবিধান কবে কার্যকর হয়েছিল?",
            "as" to "ভাৰতৰ সংবিধান কেতিয়া কাৰ্যকৰী হৈছিল?",
            "gu" to "ભારતનું બંધારણ ક્યારે અમલમાં આવ્યું?",
            "or" to "ଭାରତର ସମ୍ବିଧାନ କେବେ ଲାଗୁ ହୋଇଥିଲା?",
            "pa" to "ਭਾਰਤ ਦਾ ਸੰਵਿਧਾਨ ਕਦੋਂ ਲਾਗੂ ਹੋਇਆ?",
            "mni" to "ꯚꯥꯔꯠꯀꯤ ꯁꯪꯕꯤꯙꯥꯟ ꯀꯩꯗꯧꯉꯩꯗ ꯆꯠꯅꯈꯤ?"
        )

        samples.forEach { (lang, text) ->
            val result = EducationalTranslationEngine.validateTranslationOutput(
                targetLanguageCode = lang,
                translatedText = text,
                sourceText = "When did the Constitution of India come into force?"
            )
            assertTrue("Expected $lang to pass validation, got: ${result.errorMessage}", result.isValid)
        }
    }

    @Test
    fun rejectsForeignIndicScriptContamination() {
        val teluguInMalayalam = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "ml",
            translatedText = "భారత రాజ్యాంగం ఎప్పుడు అమలులోకి వచ్చింది?",
            sourceText = "When did the Constitution of India come into force?"
        )
        assertFalse(teluguInMalayalam.isValid)

        val hindiInTelugu = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "te",
            translatedText = "भारत का संविधान कब लागू हुआ था?",
            sourceText = "When did the Constitution of India come into force?"
        )
        assertFalse(hindiInTelugu.isValid)

        val indicInEnglish = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "en",
            translatedText = "Constitution of India భారత రాజ్యాంగం",
            sourceText = "Constitution of India"
        )
        assertFalse(indicInEnglish.isValid)
    }

    @Test
    fun rejectsUntranslatedEnglishForIndicTarget() {
        val res = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = "te",
            translatedText = "When did the Constitution of India come into force?",
            sourceText = "When did the Constitution of India come into force?"
        )
        assertFalse(res.isValid)
    }
}
