package com.example.ui.components

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PostLoginWelcomeOverlayTest {

    @Test
    fun `formatWelcomeAppName strips unwanted language and medium bracket suffixes`() {
        assertEquals("APPSC Group 2", formatWelcomeAppName("APPSC Group 2 (English)"))
        assertEquals("APPSC Group 2", formatWelcomeAppName("APPSC Group 2 (Hindi)"))
        assertEquals("APPSC Group 2", formatWelcomeAppName("APPSC Group 2 (English / Hindi)"))
        assertEquals("APPSC Group 2", formatWelcomeAppName("APPSC Group 2 (English/Hindi)"))
        assertEquals("SSC CGL", formatWelcomeAppName("SSC CGL [English/Hindi]"))
        assertEquals("TSPSC Group 1", formatWelcomeAppName("TSPSC Group 1 (Telugu Medium)"))
        assertEquals("UPPSC PCS", formatWelcomeAppName("UPPSC PCS (English & Hindi)"))
        assertEquals("RRB NTPC", formatWelcomeAppName("RRB NTPC (Bilingual)"))
        assertEquals("Learning Academy", formatWelcomeAppName("   "))
        assertEquals("Learning Academy", formatWelcomeAppName(null))
    }

    @Test
    fun `formatWelcomeAppName preserves genuine exam parenthetical abbreviations`() {
        assertEquals(
            "AP Panchayat Development Officer (PDO)",
            formatWelcomeAppName("AP Panchayat Development Officer (PDO) (English)")
        )
        assertEquals(
            "BPSC TRE (Teacher Recruitment)",
            formatWelcomeAppName("BPSC TRE (Teacher Recruitment) (Hindi)")
        )
        assertEquals(
            "Odisha OSSSC CRE (RI, ARI & Amin)",
            formatWelcomeAppName("Odisha OSSSC CRE (RI, ARI & Amin)")
        )
    }

    @Test
    fun `all 264 apps produce clean non-empty welcome names without language brackets`() {
        val candidatePaths = listOf(
            File("src/main/assets/apps_config.json"),
            File("app/src/main/assets/apps_config.json")
        )
        val appsConfigFile = candidatePaths.firstOrNull { it.exists() }
            ?: error("Could not locate apps_config.json")
        val raw = appsConfigFile.readText()
        val parsed = JsonParser.parseString(raw)
        val array = if (parsed.isJsonArray) {
            parsed.asJsonArray
        } else {
            parsed.asJsonObject.getAsJsonArray("apps")
        }
        assertEquals("Expected 264 apps in apps_config.json", 264, array.size())

        for (i in 0 until array.size()) {
            val app = array[i].asJsonObject
            val originalName = app.get("name")?.asString.orEmpty()
            val welcomeName = formatWelcomeAppName(originalName)
            assertTrue("Blank welcome name for index $i", welcomeName.isNotBlank())
            assertFalse(
                "Language bracket leaked for $originalName -> $welcomeName",
                Regex("""[\(\[]\s*(english|hindi|telugu|tamil|kannada|malayalam|marathi|gujarati|bengali|odia|punjabi|assamese)\b""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(welcomeName)
            )
            // Simulate MediumStandardizer appending (English) before passing to welcome overlay
            val standardized = "$originalName (English)"
            assertEquals(welcomeName, formatWelcomeAppName(standardized))
        }
    }

    @Test
    fun `welcomeOnceGate fires strictly once per login and resets cleanly for repeated login`() {
        val gate = WelcomeOnceGate()
        assertFalse(gate.hasFired())
        assertTrue(gate.tryAcquire())
        assertTrue(gate.hasFired())
        // Recomposition or duplicate auth callback must never trigger a second welcome
        assertFalse(gate.tryAcquire())
        assertFalse(gate.tryAcquire())

        // After logout / new login session or app switch on LoginScreen
        gate.reset()
        assertFalse(gate.hasFired())
        assertTrue(gate.tryAcquire())
    }
}
