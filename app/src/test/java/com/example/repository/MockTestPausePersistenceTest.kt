package com.example.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.db.AppDatabase
import com.example.model.GeneratedMockTest
import com.example.model.Question
import com.example.model.withPausedProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class MockTestPausePersistenceTest {

    @Test
    fun `paused mock progress round trips through Room`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val appId = "andhra-pradesh-appsc-group-2-en"
            val questions = (1..3).map { number ->
                Question(
                    id = "mock-q$number",
                    appId = appId,
                    subjectId = "subject-polity",
                    questionText = "Question $number?",
                    options = mapOf("A" to "Alpha", "B" to "Beta"),
                    correctOption = "A"
                )
            }
            val activeTest = GeneratedMockTest(
                id = "paused-mock-test",
                appId = appId,
                title = "Paused Group 2 Mock",
                subjectConfigs = emptyList(),
                totalQuestions = questions.size,
                positiveMarks = 1.0,
                negativeMarks = 0.25,
                durationMinutes = 45,
                questions = questions
            )
            val pausedTest = activeTest.withPausedProgress(
                currentIndex = 1,
                remainingSeconds = 1_287,
                timeTakenSeconds = 1_413,
                markedForReview = setOf("mock-q2"),
                skippedQuestions = setOf("mock-q3"),
                userAnswers = mapOf("mock-q1" to "B")
            ).copy(status = "In Progress")

            db.generatedMockTestDao().insertMockTest(pausedTest.toEntity())
            val restored = db.generatedMockTestDao()
                .getAllMockTests(appId)
                .first()
                .single()
                .toDomainModel()

            assertEquals("In Progress", restored.status)
            assertEquals(1, restored.currentIndex)
            assertEquals(1_287, restored.remainingSeconds)
            assertEquals(1_413, restored.timeTakenSeconds)
            assertEquals(mapOf("mock-q1" to "B"), restored.userAnswers)
            assertEquals(setOf("mock-q2"), restored.markedForReview)
            assertEquals(setOf("mock-q3"), restored.skippedQuestions)
        } finally {
            db.close()
        }
    }
}
