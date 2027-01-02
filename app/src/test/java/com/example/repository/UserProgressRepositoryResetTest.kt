package com.example.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.db.AppDatabase
import com.example.db.BookmarkEntity
import com.example.db.TestResultEntity
import com.example.db.UserProgressEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UserProgressRepositoryResetTest {

    @Test
    fun `mock reset preserves non-mock and other app results`() = runBlocking {
        val db = createDatabase()
        try {
            val dao = db.testResultDao()
            dao.insertResult(testResult("exam-a", "FULL_LENGTH"))
            dao.insertResult(testResult("exam-a", "PRACTICE_SET"))
            dao.insertResult(testResult("exam-b", "FULL_LENGTH"))

            UserProgressRepository(db).clearMockTestsProgress("exam-a")

            assertEquals(
                listOf("PRACTICE_SET"),
                dao.getAllResultsDirect("exam-a").map { it.testType }
            )
            assertEquals(1, dao.getAllResultsDirect("exam-b").size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `full reset preserves bookmarks and other app progress`() = runBlocking {
        val db = createDatabase()
        try {
            db.userProgressDao().upsertProgress(
                UserProgressEntity(appId = "exam-a", savedTopicIds = listOf("saved-topic"), totalXp = 500)
            )
            db.userProgressDao().upsertProgress(UserProgressEntity(appId = "exam-b", totalXp = 250))
            db.bookmarkDao().insertBookmark(
                BookmarkEntity(
                    id = "saved-question",
                    appId = "exam-a",
                    subjectId = "subject-a",
                    questionText = "Question",
                    optionA = "A",
                    optionB = "B",
                    optionC = "C",
                    optionD = "D",
                    correctOption = "A"
                )
            )
            db.testResultDao().insertResult(testResult("exam-a", "PRACTICE_SET"))
            db.testResultDao().insertResult(testResult("exam-b", "PRACTICE_SET"))

            UserProgressRepository(db).clearAllUserProgress("exam-a")

            val cleared = db.userProgressDao().getUserProgressDirect("exam-a")!!
            assertEquals(0, cleared.totalXp)
            assertEquals(listOf("saved-topic"), cleared.savedTopicIds)
            assertEquals(250, db.userProgressDao().getUserProgressDirect("exam-b")!!.totalXp)
            assertTrue(db.bookmarkDao().isBookmarked("saved-question", "exam-a"))
            assertEquals(0, db.testResultDao().getAllResultsDirect("exam-a").size)
            assertEquals(1, db.testResultDao().getAllResultsDirect("exam-b").size)
        } finally {
            db.close()
        }
    }

    private fun createDatabase(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun testResult(appId: String, testType: String) = TestResultEntity(
        appId = appId,
        testTitle = "$testType test",
        testType = testType,
        totalQuestions = 10,
        correctAnswers = 7,
        wrongAnswers = 3,
        unanswered = 0,
        scorePercentage = 70f,
        accuracy = "70%",
        timeTakenSeconds = 600
    )
}
