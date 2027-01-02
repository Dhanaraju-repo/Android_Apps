package com.example.util

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShuffledOptionIndexJsonParserTest {

    private fun buildIvcPayload(
        count: Int,
        oneBased: Boolean,
        declaredIndexing: String = "0-based"
    ): String {
        val questions = JSONArray()
        for (i in 1..count) {
            val zeroCorrect = (i - 1) % 4
            val opts = JSONArray().apply {
                for (o in 0..3) {
                    put(if (o == zeroCorrect) "Correct Answer #$i" else "Distractor ${o + 1} for #$i")
                }
            }
            val qObj = JSONObject().apply {
                put("id", "IVC-HQ-${i.toString().padStart(3, '0')}")
                put("question", "Harappan archaeological question number $i?")
                put("options", opts)
                put("correct_answer", "Correct Answer #$i")
                put("correct_option_index", if (oneBased) zeroCorrect + 1 else zeroCorrect)
                put("explanation", "Explanation for IVC question $i.")
                put("category", if (i % 2 == 0) "Major Sites" else "Chronology")
                put("difficulty", "Highly Important")
            }
            questions.put(qObj)
        }
        val shuffleInfo = JSONObject().apply {
            put("options_shuffled", true)
            put("answer_indices_recalculated", true)
            put("indexing", declaredIndexing)
            put("answer_index_distribution", JSONObject().apply {
                put("0", count / 4)
                put("1", count / 4)
                put("2", count / 4)
                put("3", count / 4)
            })
        }
        return JSONObject().apply {
            put("topic", "Indus Valley Civilization / Harappan Civilization")
            put("questions", questions)
            put("shuffle_info", shuffleInfo)
        }.toString()
    }

    @Test
    fun parses300OneBasedShuffledQuestionsAndFlagsShuffleInfoMismatch() {
        val json = buildIvcPayload(count = 300, oneBased = true, declaredIndexing = "0-based")

        val validation = SyllabusJsonParser.validateJson(json)
        assertTrue("Expected valid 300-Q payload: ${validation.errorMessage}", validation.isValid)
        assertEquals(300, validation.totalMcqs)

        val parsed = SyllabusJsonParser.parseJson(json, "andhra-pradesh-appsc-group-2")
        assertTrue(parsed is SyllabusParseResult.HierarchyMcqs)
        val pkg = (parsed as SyllabusParseResult.HierarchyMcqs).packages.single()
        assertEquals("Indus Valley Civilization / Harappan Civilization", pkg.topicName)
        val qs = pkg.subtopicPackages.single().questions
        assertEquals(300, qs.size)

        val expectedLetters = listOf("A", "B", "C", "D")
        qs.forEachIndexed { idx, q ->
            val expectedKey = expectedLetters[idx % 4]
            assertEquals("IVC-HQ-${(idx + 1).toString().padStart(3, '0')}", q.id)
            assertEquals(expectedKey, q.correctOption)
            assertEquals("Correct Answer #${idx + 1}", q.options[expectedKey])
            assertEquals("Highly Important", q.difficulty)
            assertEquals("Explanation for IVC question ${idx + 1}.", q.explanation)
            assertTrue(q.customFields["category"] == "Chronology" || q.customFields["category"] == "Major Sites")
            assertEquals("true", q.customFields["optionsShuffled"])
            assertEquals("1-based", q.customFields["detectedIndexing"])
            assertNotNull(q.customFields["shuffleIndexingWarning"])
        }
    }

    @Test
    fun parsesZeroBasedShuffledQuestionsWithoutWarning() {
        val json = buildIvcPayload(count = 12, oneBased = false, declaredIndexing = "0-based")
        val validation = SyllabusJsonParser.validateJson(json)
        assertTrue(validation.errorMessage.orEmpty(), validation.isValid)
        assertEquals(12, validation.totalMcqs)

        val parsed = SyllabusJsonParser.parseJson(json, "andhra-pradesh-appsc-group-2") as SyllabusParseResult.HierarchyMcqs
        val qs = parsed.packages.single().subtopicPackages.single().questions
        assertEquals("A", qs[0].correctOption)
        assertEquals("B", qs[1].correctOption)
        assertEquals("C", qs[2].correctOption)
        assertEquals("D", qs[3].correctOption)
        assertEquals("0-based", qs[0].customFields["detectedIndexing"])
        assertEquals(null, qs[0].customFields["shuffleIndexingWarning"])
    }

    @Test
    fun preservesExactShuffledOptionOrderForSuppliedSampleRecords() {
        val json = """
        {
          "topic": "Indus Valley Civilization / Harappan Civilization",
          "questions": [
            {
              "id": "IVC-HQ-001",
              "question": "The mature phase of the Harappan urban civilization is generally dated to",
              "options": ["c. 2600–1900 BCE", "c. 3200–2800 BCE", "c. 1500–600 BCE", "c. 600–300 BCE"],
              "correct_answer": "c. 2600–1900 BCE",
              "correct_option_index": 1,
              "explanation": "Mature Harappan range.",
              "category": "Chronology",
              "difficulty": "Highly Important"
            },
            {
              "id": "IVC-HQ-004",
              "question": "Harappa is situated in present-day",
              "options": ["Sindh, Pakistan", "Punjab, Pakistan", "Gujarat, India", "Haryana, India"],
              "correct_answer": "Punjab, Pakistan",
              "correct_option_index": 2,
              "explanation": "Punjab province.",
              "category": "Geography",
              "difficulty": "Highly Important"
            },
            {
              "id": "IVC-HQ-005",
              "question": "Mohenjo-daro is located in present-day",
              "options": ["Balochistan, Pakistan", "Gujarat, India", "Punjab, Pakistan", "Sindh, Pakistan"],
              "correct_answer": "Sindh, Pakistan",
              "correct_option_index": 4,
              "explanation": "Sindh region.",
              "category": "Geography",
              "difficulty": "Highly Important"
            }
          ]
        }
        """.trimIndent()

        assertTrue(SyllabusJsonParser.validateJson(json).isValid)
        val qs = (SyllabusJsonParser.parseJson(json, "andhra-pradesh-appsc-group-2") as SyllabusParseResult.HierarchyMcqs)
            .packages.single().subtopicPackages.single().questions
        assertEquals("A", qs[0].correctOption)
        assertEquals("B", qs[1].correctOption)
        assertEquals("D", qs[2].correctOption)
        assertEquals("Sindh, Pakistan", qs[2].options["D"])
        assertEquals("Balochistan, Pakistan", qs[2].options["A"])
    }

    @Test
    fun rejectsMalformedStrayBraceJsonWithExactSyntaxError() {
        val malformed = """
        {
          "topic": "Indus Valley Civilization / Harappan Civilization",
          },
          "questions": []
        }
        """.trimIndent()
        val result = SyllabusJsonParser.validateJson(malformed)
        assertFalse(result.isValid)
        assertTrue(result.errorMessage.orEmpty().contains("JSON Syntax Error", ignoreCase = true))
    }

    @Test
    fun rejectsMismatchedCorrectOptionIndexAndNonIntegerIndex() {
        val mismatch = """
        {
          "topic": "IVC",
          "questions": [
            {
              "id": "IVC-BAD-1",
              "question": "Where is Harappa?",
              "options": ["Sindh", "Punjab", "Gujarat", "Haryana"],
              "correct_answer": "Punjab",
              "correct_option_index": 4
            }
          ]
        }
        """.trimIndent()
        val mismatchRes = SyllabusJsonParser.validateJson(mismatch)
        assertFalse(mismatchRes.isValid)
        assertTrue(mismatchRes.errorMessage.orEmpty().contains("IVC-BAD-1"))

        val nonInt = """
        {
          "topic": "IVC",
          "questions": [
            {
              "id": "IVC-BAD-2",
              "question": "Where is Harappa?",
              "options": ["Sindh", "Punjab", "Gujarat", "Haryana"],
              "correct_answer": "Punjab",
              "correct_option_index": "two"
            }
          ]
        }
        """.trimIndent()
        val nonIntRes = SyllabusJsonParser.validateJson(nonInt)
        assertFalse(nonIntRes.isValid)
        assertTrue(nonIntRes.errorMessage.orEmpty().contains("IVC-BAD-2"))
    }
}
