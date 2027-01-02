import com.example.data.SampleData

import com.example.model.GeneratedMockTest
import org.junit.Assert.assertEquals
import org.junit.Test

class GeneratedMockTestMergeTest {

    @Test
    fun `persisted test with former demo id retains user progress`() {
        val savedTest = GeneratedMockTest(
            id = "mock-01",
            appId = "appsc-group2",
            title = "Saved practice test",
            subjectConfigs = emptyList(),
            totalQuestions = 2,
            positiveMarks = 1.0,
            negativeMarks = 0.25,
            durationMinutes = 30,
            questions = emptyList(),
            status = "In Progress",
            currentIndex = 1,
            userAnswers = mapOf("question-1" to "Option B"),
            markedForReview = setOf("question-2")
        )

        assertEquals(
            listOf(savedTest),
            SampleData.mergePersistedGeneratedMockTests(emptyList(), listOf(savedTest))
        )
    }
}
