package com.example.model

/**
 * Defines the 4 independent practice sections for customizable appearance & settings:
 * 1. Sets & Subtopics Practice
 * 2. Current Affairs Practice
 * 3. Mock Tests
 * 4. Bookmarks Practice
 */
enum class PracticeSectionType(
    val id: String,
    val displayName: String,
    val tabLabel: String,
    val prefKey: String
) {
    SETS_SUBTOPICS(
        id = "sets_subtopics",
        displayName = "Sets & Subtopics Practice",
        tabLabel = "Sets & Subtopics",
        prefKey = "effect_sets_subtopics_practice"
    ),
    CURRENT_AFFAIRS(
        id = "current_affairs",
        displayName = "Current Affairs Practice",
        tabLabel = "Current Affairs",
        prefKey = "effect_ca_practice"
    ),
    MOCK_TESTS(
        id = "mock_tests",
        displayName = "Mock Tests",
        tabLabel = "Mock Tests",
        prefKey = "effect_mock_tests_practice"
    ),
    BOOKMARKS(
        id = "bookmarks",
        displayName = "Bookmarks Practice",
        tabLabel = "Bookmarks",
        prefKey = "effect_bookmarks_practice"
    );

    companion object {
        fun fromId(id: String?): PracticeSectionType {
            return entries.find { it.id.equals(id, ignoreCase = true) } ?: SETS_SUBTOPICS
        }
    }
}
