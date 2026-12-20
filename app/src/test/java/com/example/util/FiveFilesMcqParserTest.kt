package com.example.util

import com.example.AppApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class FiveFilesMcqParserTest {

    @Test
    fun testFile1_IndusValleyCivilization() {
        val json = """
            {
              "topic": "Indus Valley Civilization / Harappan Civilization",
              "questions": [
                {
                  "id": "IVC-HQ-001",
                  "question": "The mature phase of the Harappan urban civilization is generally dated to",
                  "options": {
                    "A": "c. 2600–1900 BCE",
                    "B": "c. 3200–2800 BCE",
                    "C": "c. 1500–600 BCE",
                    "D": "c. 600–300 BCE"
                  },
                  "answer": "c. 2600–1900 BCE"
                },
                {
                  "id": "IVC-HQ-002",
                  "question": "The earliest widely recognized urban phase of the Indus/Harappan civilization developed from",
                  "options": {
                    "A": "Earlier regional and Early Harappan traditions",
                    "B": "Vedic mahajanapadas",
                    "C": "Gupta settlements",
                    "D": "Mauryan urban centres"
                  },
                  "answer": "Earlier regional and Early Harappan traditions"
                },
                {
                  "id": "IVC-HQ-003",
                  "question": "The term “Harappan Civilization” is derived from",
                  "options": {
                    "A": "Harappa, the type-site",
                    "B": "Lothal, the port settlement",
                    "C": "Dholavira, the water-management centre",
                    "D": "Mohenjo-daro, the largest city"
                  },
                  "answer": "Harappa, the type-site"
                }
              ]
            }
        """.trimIndent()

        val vRes = SyllabusJsonParser.validateJson(json)
        assertTrue(vRes.isValid)
        assertEquals(3, vRes.totalMcqs)

        val parseRes = SyllabusJsonParser.parseJson(json, "test-app")
        assertTrue(parseRes is SyllabusParseResult.HierarchyMcqs)
        val pkgs = (parseRes as SyllabusParseResult.HierarchyMcqs).packages
        val totalParsedQs = pkgs.sumOf { p -> p.subtopicPackages.sumOf { it.questions.size } }
        assertEquals(3, totalParsedQs)
    }

    @Test
    fun testFile2_AndhraCholas() {
        val json = """
            {
              "topic": "Andhra Cholas",
              "subtopics": [
                {
                  "subtopic": "Origins, Renadu & Historical Background",
                  "mcqs": [
                    {
                      "id": "andhra_cholas_001",
                      "question": "Which dynasty is commonly referred to as the Renati Cholas in Andhra history?",
                      "options": {
                        "A": "The Imperial Cholas of Thanjavur",
                        "B": "The Cholas who ruled the Renadu region",
                        "C": "The Pallavas of Kanchi",
                        "D": "The Eastern Chalukyas of Vengi"
                      },
                      "answer": "The Cholas who ruled the Renadu region"
                    },
                    {
                      "id": "andhra_cholas_002",
                      "question": "What does the term Renati Cholas primarily indicate?",
                      "options": {
                        "A": "Cholas associated with the Renadu region",
                        "B": "Cholas of northern Bengal",
                        "C": "Cholas of Kerala",
                        "D": "Cholas of Kashmir"
                      },
                      "answer": "Cholas associated with the Renadu region"
                    },
                    {
                      "id": "andhra_cholas_003",
                      "question": "Which broad area is associated with the Renadu Cholas?",
                      "options": {
                        "A": "Present-day Rayalaseema region of Andhra Pradesh",
                        "B": "Coastal Bengal",
                        "C": "Kashmir Valley",
                        "D": "Malwa"
                      },
                      "answer": "Present-day Rayalaseema region of Andhra Pradesh"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val vRes = SyllabusJsonParser.validateJson(json)
        assertTrue(vRes.isValid)
        assertEquals(3, vRes.totalMcqs)
    }

    @Test
    fun testFile3_GenderAndEducation() {
        val json = """
            {
              "title": "Gender and Education",
              "units": [
                {
                  "name": "Meaning of Gender",
                  "questions": [
                    {
                      "uid": "gender_education_001",
                      "prompt": "Gender refers to",
                      "choices": {
                        "A": "Socially constructed roles, expectations and relations associated with being male, female or another identity",
                        "B": "Biological chromosomes only",
                        "C": "Age-related development only",
                        "D": "Economic status only"
                      },
                      "key": "Socially constructed roles, expectations and relations associated with being male, female or another identity"
                    },
                    {
                      "uid": "gender_education_002",
                      "prompt": "Sex primarily refers to",
                      "choices": {
                        "A": "Biological characteristics",
                        "B": "Social expectations only",
                        "C": "School achievement",
                        "D": "Occupational status"
                      },
                      "key": "Biological characteristics"
                    },
                    {
                      "uid": "gender_education_003",
                      "prompt": "The main difference between sex and gender is that",
                      "choices": {
                        "A": "Sex is primarily biological while gender is socially constructed",
                        "B": "Both are exactly identical concepts",
                        "C": "Gender is always biological",
                        "D": "Sex is determined only by culture"
                      },
                      "key": "Sex is primarily biological while gender is socially constructed"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val vRes = SyllabusJsonParser.validateJson(json)
        assertTrue(vRes.isValid)
        assertEquals(3, vRes.totalMcqs)
    }

    @Test
    fun testFile4_DiseaseBurdenIndia() {
        val json = """
            {
              "subject_topic": "Disease burden in India",
              "items": [
                {
                  "question_id": "disease_burden_india_001",
                  "stem": "Disease burden broadly refers to:",
                  "choices": [
                    {
                      "label": "A",
                      "text": "The impact of diseases and health conditions on a population, including illness, disability and premature death"
                    },
                    {
                      "label": "B",
                      "text": "Only the number of hospitals"
                    },
                    {
                      "label": "C",
                      "text": "Only deaths from infectious diseases"
                    },
                    {
                      "label": "D",
                      "text": "Only healthcare expenditure"
                    }
                  ],
                  "correct_answer_text": "The impact of diseases and health conditions on a population, including illness, disability and premature death"
                },
                {
                  "question_id": "disease_burden_india_002",
                  "stem": "DALY stands for:",
                  "choices": [
                    {
                      "label": "A",
                      "text": "Disability-Adjusted Life Year"
                    },
                    {
                      "label": "B",
                      "text": "Disease-Adjusted Life Yield"
                    },
                    {
                      "label": "C",
                      "text": "Disability-Affected Life Year"
                    },
                    {
                      "label": "D",
                      "text": "Death-Adjusted Living Year"
                    }
                  ],
                  "correct_answer_text": "Disability-Adjusted Life Year"
                },
                {
                  "question_id": "disease_burden_india_003",
                  "stem": "One DALY can be interpreted broadly as:",
                  "choices": [
                    {
                      "label": "A",
                      "text": "One lost year of healthy life"
                    },
                    {
                      "label": "B",
                      "text": "One year spent in hospital"
                    },
                    {
                      "label": "C",
                      "text": "One year of employment lost only"
                    },
                    {
                      "label": "D",
                      "text": "One death in a population"
                    }
                  ],
                  "correct_answer_text": "One lost year of healthy life"
                }
              ]
            }
        """.trimIndent()

        val vRes = SyllabusJsonParser.validateJson(json)
        assertTrue(vRes.isValid)
        assertEquals(3, vRes.totalMcqs)
    }

    @Test
    fun testFile5_TelanganaDemographics() {
        val json = """
            {
              "topic_name": "Demographic Features of Telangana Economy",
              "subtopic_groups": [
                {
                  "heading": "Population Size and Census Basics",
                  "question_bank": [
                    {
                      "number": "tg_demo_001",
                      "text": "According to the 2011 Census, the population of Telangana was",
                      "answers": {
                        "A": "2,50,03,674",
                        "B": "3,50,03,674",
                        "C": "4,50,03,674",
                        "D": "5,50,03,674"
                      },
                      "correct": "3,50,03,674"
                    },
                    {
                      "number": "tg_demo_002",
                      "text": "The approximate population of Telangana according to the 2011 Census was",
                      "answers": {
                        "A": "2.50 crore",
                        "B": "3.50 crore",
                        "C": "4.50 crore",
                        "D": "5.50 crore"
                      },
                      "correct": "3.50 crore"
                    },
                    {
                      "number": "tg_demo_003",
                      "text": "Telangana’s population in 2011 was approximately what percentage of India’s population?",
                      "answers": {
                        "A": "1.89%",
                        "B": "2.89%",
                        "C": "3.89%",
                        "D": "4.89%"
                      },
                      "correct": "2.89%"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val vRes = SyllabusJsonParser.validateJson(json)
        assertTrue(vRes.isValid)
        assertEquals(3, vRes.totalMcqs)
    }
}
