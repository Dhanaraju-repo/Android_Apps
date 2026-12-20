package com.example.util

import android.content.Context
import com.example.AppScreen
import com.example.data.SampleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object NavigationStateSaver {
    private const val PREFS_NAME = "appsc_last_screen_prefs"
    private const val KEY_ROUTE = "last_screen_route"
    private const val KEY_SUBJECT_ID = "last_subject_id"
    private const val KEY_UNIT_ID = "last_unit_id"
    private const val KEY_TOPIC_ID = "last_topic_id"
    private const val KEY_SET_ID = "last_set_id"
    private const val KEY_SET_NUMBER = "last_set_number"
    private const val KEY_SET_TITLE = "last_set_title"
    private const val KEY_SECTION = "last_section"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun scopedKey(scope: String, baseKey: String): String = "$scope|$baseKey"

    fun saveLastScreen(context: Context, screen: AppScreen) {
        val appContext = context.applicationContext ?: context
        val scope = TenantAuthManager.buildLocalScopeKey(context = appContext, includeUserScope = true)
        ioScope.launch {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return@launch
            val editor = prefs.edit()

            when (screen) {
                is AppScreen.Home -> editor.putString(scopedKey(scope, KEY_ROUTE), "home")
                is AppScreen.CurrentAffairs -> editor.putString(scopedKey(scope, KEY_ROUTE), "current_affairs")
                is AppScreen.Performance -> editor.putString(scopedKey(scope, KEY_ROUTE), "performance")
                is AppScreen.Subscription -> editor.putString(scopedKey(scope, KEY_ROUTE), "subscription")
                is AppScreen.Profile -> editor.putString(scopedKey(scope, KEY_ROUTE), "profile")
                is AppScreen.SavedQuestions -> editor.putString(scopedKey(scope, KEY_ROUTE), "saved_questions")
                is AppScreen.Notifications -> editor.putString(scopedKey(scope, KEY_ROUTE), "notifications")
                is AppScreen.MockTests -> editor.putString(scopedKey(scope, KEY_ROUTE), "mock_tests")
                is AppScreen.AvailableMockTests -> editor.putString(scopedKey(scope, KEY_ROUTE), "available_mock_tests")
                is AppScreen.MockTestGenerator -> editor.putString(scopedKey(scope, KEY_ROUTE), "mock_test_generator")
                is AppScreen.Leaderboard -> editor.putString(scopedKey(scope, KEY_ROUTE), "leaderboard")
                is AppScreen.ContactUs -> editor.putString(scopedKey(scope, KEY_ROUTE), "contact_us")
                is AppScreen.HelpSupport -> editor.putString(scopedKey(scope, KEY_ROUTE), "help_support")
                is AppScreen.FontStudio -> editor.putString(scopedKey(scope, KEY_ROUTE), "font_studio")
                is AppScreen.Settings -> editor.putString(scopedKey(scope, KEY_ROUTE), "settings")
                is AppScreen.AnimationStudio -> editor.putString(scopedKey(scope, KEY_ROUTE), "animation_studio")
                is AppScreen.CardDesignStudio -> editor.putString(scopedKey(scope, KEY_ROUTE), "card_design_studio")
                is AppScreen.AdminDashboard -> editor.putString(scopedKey(scope, KEY_ROUTE), "admin_dashboard")
                is AppScreen.VoiceLearning -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "voice_learning")
                    editor.putString(scopedKey(scope, KEY_SECTION), screen.moduleName)
                    editor.putString(scopedKey(scope, KEY_SUBJECT_ID), screen.subjectId ?: "")
                    editor.putString(scopedKey(scope, KEY_TOPIC_ID), screen.topicId ?: "")
                }
                is AppScreen.LegalSupport -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "legal_support")
                    editor.putString(scopedKey(scope, KEY_SECTION), screen.initialSection ?: "")
                }
                is AppScreen.SyllabusExplorer -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "units")
                    editor.putString(scopedKey(scope, KEY_SUBJECT_ID), screen.subjectId)
                }
                is AppScreen.UnitTopics -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "topics")
                    editor.putString(scopedKey(scope, KEY_SUBJECT_ID), screen.subjectId)
                    editor.putString(scopedKey(scope, KEY_UNIT_ID), screen.unitId)
                }
                is AppScreen.TopicSets -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "sets")
                    editor.putString(scopedKey(scope, KEY_SUBJECT_ID), screen.subjectId)
                    editor.putString(scopedKey(scope, KEY_UNIT_ID), screen.unitId)
                    editor.putString(scopedKey(scope, KEY_TOPIC_ID), screen.topicId)
                }
                is AppScreen.SetSubtopics -> {
                    editor.putString(scopedKey(scope, KEY_ROUTE), "subtopics")
                    editor.putString(scopedKey(scope, KEY_SUBJECT_ID), screen.subjectId)
                    editor.putString(scopedKey(scope, KEY_UNIT_ID), screen.unitId)
                    editor.putString(scopedKey(scope, KEY_TOPIC_ID), screen.topicId)
                    editor.putString(scopedKey(scope, KEY_SET_ID), screen.setId)
                    editor.putInt(scopedKey(scope, KEY_SET_NUMBER), screen.setNumber)
                    editor.putString(scopedKey(scope, KEY_SET_TITLE), screen.setTitle)
                }
                else -> {
                    // Do not persist transient screens (Login, PaymentGateway, Result, PracticeArena, etc.)
                    return@launch
                }
            }
            editor.apply()
        }
    }

    fun restoreLastScreen(context: Context): AppScreen? {
        val appContext = context.applicationContext ?: context
        val scope = TenantAuthManager.buildLocalScopeKey(context = appContext, includeUserScope = true)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return null
        val route = prefs.getString(scopedKey(scope, KEY_ROUTE), null) ?: return null
        val activeAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)

        return when (route) {
            "home" -> AppScreen.Home
            "current_affairs" -> AppScreen.CurrentAffairs
            "performance" -> AppScreen.Performance
            "subscription" -> AppScreen.Subscription
            "profile" -> AppScreen.Profile
            "saved_questions" -> AppScreen.SavedQuestions
            "notifications" -> AppScreen.Notifications
            "mock_tests" -> AppScreen.MockTests
            "available_mock_tests" -> AppScreen.AvailableMockTests
            "mock_test_generator" -> AppScreen.MockTestGenerator
            "leaderboard" -> AppScreen.Leaderboard
            "contact_us" -> AppScreen.ContactUs
            "help_support" -> AppScreen.HelpSupport
            "font_studio" -> AppScreen.FontStudio
            "settings" -> AppScreen.Settings
            "animation_studio" -> AppScreen.AnimationStudio
            "card_design_studio" -> AppScreen.CardDesignStudio
            "admin_dashboard" -> AppScreen.AdminDashboard
            "voice_learning" -> AppScreen.VoiceLearning(
                moduleName = prefs.getString(scopedKey(scope, KEY_SECTION), "AUDIO_LESSONS")?.takeIf { it.isNotBlank() } ?: "AUDIO_LESSONS",
                subjectId = prefs.getString(scopedKey(scope, KEY_SUBJECT_ID), null)?.takeIf { it.isNotBlank() },
                topicId = prefs.getString(scopedKey(scope, KEY_TOPIC_ID), null)?.takeIf { it.isNotBlank() }
            )
            "legal_support" -> {
                val section = prefs.getString(scopedKey(scope, KEY_SECTION), null)?.takeIf { it.isNotBlank() }
                AppScreen.LegalSupport(section)
            }
            "units" -> {
                val subjectId = prefs.getString(scopedKey(scope, KEY_SUBJECT_ID), null) ?: return AppScreen.Home
                val subject = SampleData.getSubjectsForApp(activeAppId).find { it.id == subjectId }
                if (subject != null) {
                    AppScreen.SyllabusExplorer(subjectId, subject)
                } else {
                    AppScreen.Home
                }
            }
            "topics" -> {
                val subjectId = prefs.getString(scopedKey(scope, KEY_SUBJECT_ID), null) ?: return AppScreen.Home
                val unitId = prefs.getString(scopedKey(scope, KEY_UNIT_ID), null) ?: return AppScreen.Home
                val subject = SampleData.getSubjectsForApp(activeAppId).find { it.id == subjectId }
                val unit = subject?.units?.find { it.id == unitId }
                if (subject != null && unit != null) {
                    AppScreen.UnitTopics(subjectId, unitId, subject, unit)
                } else if (subject != null) {
                    AppScreen.SyllabusExplorer(subjectId, subject)
                } else {
                    AppScreen.Home
                }
            }
            "sets" -> {
                val subjectId = prefs.getString(scopedKey(scope, KEY_SUBJECT_ID), null) ?: return AppScreen.Home
                val unitId = prefs.getString(scopedKey(scope, KEY_UNIT_ID), null) ?: return AppScreen.Home
                val topicId = prefs.getString(scopedKey(scope, KEY_TOPIC_ID), null) ?: return AppScreen.Home
                val subject = SampleData.getSubjectsForApp(activeAppId).find { it.id == subjectId }
                val unit = subject?.units?.find { it.id == unitId }
                val topic = unit?.topics?.find { it.id == topicId }
                if (subject != null && unit != null && topic != null) {
                    AppScreen.TopicSets(subjectId, unitId, topicId, subject, unit, topic)
                } else {
                    AppScreen.Home
                }
            }
            "subtopics" -> {
                val subjectId = prefs.getString(scopedKey(scope, KEY_SUBJECT_ID), null) ?: return AppScreen.Home
                val unitId = prefs.getString(scopedKey(scope, KEY_UNIT_ID), null) ?: return AppScreen.Home
                val topicId = prefs.getString(scopedKey(scope, KEY_TOPIC_ID), null) ?: return AppScreen.Home
                val setId = prefs.getString(scopedKey(scope, KEY_SET_ID), "") ?: ""
                val setNumber = prefs.getInt(scopedKey(scope, KEY_SET_NUMBER), 1)
                val setTitle = prefs.getString(scopedKey(scope, KEY_SET_TITLE), "") ?: ""
                val subject = SampleData.getSubjectsForApp(activeAppId).find { it.id == subjectId }
                val unit = subject?.units?.find { it.id == unitId }
                val topic = unit?.topics?.find { it.id == topicId }
                if (subject != null && unit != null && topic != null) {
                    AppScreen.SetSubtopics(
                        subjectId = subjectId,
                        unitId = unitId,
                        topicId = topicId,
                        setId = setId,
                        setNumber = setNumber,
                        setTitle = setTitle,
                        fallbackSubject = subject,
                        fallbackUnit = unit,
                        fallbackTopic = topic
                    )
                } else {
                    AppScreen.Home
                }
            }
            else -> AppScreen.Home
        }
    }

    fun clearLastScreen(context: Context) {
        try {
            val appContext = context.applicationContext ?: context
            val scope = TenantAuthManager.buildLocalScopeKey(context = appContext, includeUserScope = true)
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
            val scopePrefix = "$scope|"
            val editor = prefs.edit()
            prefs.all.keys.forEach { key ->
                if (key.startsWith(scopePrefix) || !key.contains("|")) {
                    editor.remove(key)
                }
            }
            editor.apply()
        } catch (_: Exception) {}
    }
}
