package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests verifying the 5-level full-screen learning hierarchy routes and data resolution:
 * 1. Subjects (Home) -> Units (SyllabusExplorer)
 * 2. Units (SyllabusExplorer) -> Topics (UnitTopics)
 * 3. Topics (UnitTopics) -> Sets (TopicSets)
 * 4. Sets (TopicSets) -> Subtopics (SetSubtopics)
 * 5. Subtopics (SetSubtopics) -> Content/Detail (PracticeArena)
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun hierarchyNavigationRoutes_haveDistinctStableRouteKeys() {
        val subjectId = "route-test-subject"
        val unitId = "route-test-unit"
        val topicId = "route-test-topic"
        val setId = "route-test-set"

        val homeScreen = AppScreen.Home
        val unitsScreen = AppScreen.SyllabusExplorer(subjectId)
        val topicsScreen = AppScreen.UnitTopics(subjectId, unitId)
        val setsScreen = AppScreen.TopicSets(subjectId, unitId, topicId)
        val subtopicsScreen = AppScreen.SetSubtopics(
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            setId = setId,
            setNumber = 1,
            setTitle = "Route Test Set"
        )
        val practiceDetailScreen = AppScreen.PracticeArena(
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            setName = "Route Test Subtopic",
            setId = setId,
            subtopicId = "route-test-subtopic",
            subtopicTitle = "Route Test Subtopic"
        )

        val routeKeys = listOf(
            homeScreen.routeKey,
            unitsScreen.routeKey,
            topicsScreen.routeKey,
            setsScreen.routeKey,
            subtopicsScreen.routeKey,
            practiceDetailScreen.routeKey
        )

        // All 6 hierarchy destinations must have unique, non-blank route keys
        assertEquals(6, routeKeys.distinct().size)
        assertTrue(routeKeys.all { it.isNotBlank() })
        assertEquals("units_$subjectId", unitsScreen.routeKey)
        assertEquals("topics_${subjectId}_$unitId", topicsScreen.routeKey)
        assertEquals("sets_${subjectId}_${unitId}_$topicId", setsScreen.routeKey)
        assertEquals("subtopics_${subjectId}_${unitId}_${topicId}_$setId", subtopicsScreen.routeKey)
    }
}
