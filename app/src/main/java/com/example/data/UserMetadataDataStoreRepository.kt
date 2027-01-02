package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.UserProfileModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.userMetadataPreferences: DataStore<Preferences> by preferencesDataStore(name = "user_metadata_cache")

class UserMetadataDataStoreRepository(private val context: Context) {

    private object PreferencesKeys {
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_NAME = stringPreferencesKey("user_name")
        val PHONE = stringPreferencesKey("phone")
        val TARGET_EXAM = stringPreferencesKey("target_exam")
        val TARGET_APP_ID = stringPreferencesKey("target_app_id")
        val FIREBASE_AUTH_TENANT_ID = stringPreferencesKey("firebase_auth_tenant_id")
        val FIREBASE_PROJECT_ID = stringPreferencesKey("firebase_project_id")
        val FIREBASE_UID = stringPreferencesKey("firebase_uid")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val DAILY_GOAL_QUESTIONS = intPreferencesKey("daily_goal_questions")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val IS_PRO_SUBSCRIBED = booleanPreferencesKey("is_pro_subscribed")
        val PRO_PLAN_NAME = stringPreferencesKey("pro_plan_name")
        val EXPIRES_AT = longPreferencesKey("expires_at")
        val PROFILE_IMAGE_URL = stringPreferencesKey("profile_image_url")
        val CUSTOM_PROFILE_IMAGE_URL = stringPreferencesKey("custom_profile_image_url")
        val HAS_RESET_TO_ADMIN_DEFAULT = booleanPreferencesKey("has_reset_to_admin_default")
    }

    val userProfileFlow: Flow<UserProfileModel> = context.userMetadataPreferences.data
        .map { preferences ->
            val expectedBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(context = context)
            val identity = com.example.util.TenantAuthManager.currentAccountIdentity(context = context)
            val storedAppId = preferences[PreferencesKeys.TARGET_APP_ID] ?: ""
            val storedTenantId = preferences[PreferencesKeys.FIREBASE_AUTH_TENANT_ID] ?: ""
            val isSameAccount = identity != null &&
                storedAppId == identity.appId &&
                storedTenantId == identity.firebaseAuthTenantId &&
                preferences[PreferencesKeys.FIREBASE_PROJECT_ID] == identity.firebaseProjectId &&
                preferences[PreferencesKeys.FIREBASE_UID] == identity.uid
            if (identity == null || !isSameAccount) {
                UserProfileModel(
                    name = "",
                    email = "",
                    phone = "",
                    targetExam = expectedBinding.appName,
                    targetAppId = expectedBinding.internalAppTenantId,
                    preferredLanguage = expectedBinding.medium,
                    dailyGoalQuestions = 25,
                    streakDays = 0,
                    isLoggedIn = false,
                    isProSubscribed = false,
                    proPlanName = "",
                    firebaseUid = "",
                    firebaseAuthTenantId = "",
                    firebaseProjectId = ""
                )
            } else {
                UserProfileModel(
                    email = preferences[PreferencesKeys.USER_EMAIL] ?: "",
                    name = preferences[PreferencesKeys.USER_NAME] ?: "",
                    phone = preferences[PreferencesKeys.PHONE] ?: "",
                    targetExam = preferences[PreferencesKeys.TARGET_EXAM]?.takeIf { it.isNotBlank() }
                        ?: expectedBinding.appName,
                    targetAppId = storedAppId.ifBlank { expectedBinding.internalAppTenantId },
                    preferredLanguage = preferences[PreferencesKeys.PREFERRED_LANGUAGE]?.takeIf { it.isNotBlank() }
                        ?: expectedBinding.medium,
                    dailyGoalQuestions = preferences[PreferencesKeys.DAILY_GOAL_QUESTIONS] ?: 25,
                    streakDays = preferences[PreferencesKeys.STREAK_DAYS] ?: 1,
                    isLoggedIn = preferences[PreferencesKeys.IS_LOGGED_IN] ?: false,
                    isProSubscribed = preferences[PreferencesKeys.IS_PRO_SUBSCRIBED] ?: false,
                    proPlanName = preferences[PreferencesKeys.PRO_PLAN_NAME] ?: "",
                    expiresAt = preferences[PreferencesKeys.EXPIRES_AT] ?: 0L,
                    profileImageUrl = preferences[PreferencesKeys.PROFILE_IMAGE_URL] ?: "",
                    customProfileImageUrl = preferences[PreferencesKeys.CUSTOM_PROFILE_IMAGE_URL]?.takeIf { it.isNotBlank() },
                    hasResetToAdminDefault = preferences[PreferencesKeys.HAS_RESET_TO_ADMIN_DEFAULT] ?: false,
                    firebaseUid = identity.uid,
                    firebaseAuthTenantId = identity.firebaseAuthTenantId,
                    firebaseProjectId = identity.firebaseProjectId
                )
            }
        }

    suspend fun saveUserProfile(profile: UserProfileModel, firebaseAuthTenantId: String? = null) {
        val resolvedBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = profile.targetAppId.takeIf { it.isNotBlank() },
            context = context
        )
        context.userMetadataPreferences.edit { preferences ->
            val identity = com.example.util.TenantAuthManager.currentAccountIdentity(
                appIdOverride = resolvedBinding.internalAppTenantId,
                context = context
            )?.takeIf {
                it.appId == resolvedBinding.internalAppTenantId &&
                    it.firebaseAuthTenantId == (firebaseAuthTenantId ?: resolvedBinding.firebaseAuthTenantId) &&
                    profile.firebaseUid == it.uid &&
                    profile.firebaseProjectId == it.firebaseProjectId
            }
            preferences[PreferencesKeys.USER_EMAIL] = profile.email
            preferences[PreferencesKeys.USER_NAME] = profile.name
            preferences[PreferencesKeys.PHONE] = profile.phone
            preferences[PreferencesKeys.TARGET_EXAM] = profile.targetExam
            preferences[PreferencesKeys.TARGET_APP_ID] = resolvedBinding.internalAppTenantId
            preferences[PreferencesKeys.FIREBASE_AUTH_TENANT_ID] = identity?.firebaseAuthTenantId.orEmpty()
            preferences[PreferencesKeys.FIREBASE_PROJECT_ID] = identity?.firebaseProjectId.orEmpty()
            preferences[PreferencesKeys.FIREBASE_UID] = identity?.uid.orEmpty()
            preferences[PreferencesKeys.PREFERRED_LANGUAGE] = profile.preferredLanguage
            preferences[PreferencesKeys.DAILY_GOAL_QUESTIONS] = profile.dailyGoalQuestions
            preferences[PreferencesKeys.STREAK_DAYS] = profile.streakDays
            preferences[PreferencesKeys.IS_LOGGED_IN] = identity != null && profile.isLoggedIn
            preferences[PreferencesKeys.IS_PRO_SUBSCRIBED] = identity != null && profile.isProSubscribed
            preferences[PreferencesKeys.PRO_PLAN_NAME] = if (identity != null) profile.proPlanName else ""
            preferences[PreferencesKeys.EXPIRES_AT] = if (identity != null) profile.expiresAt else 0L
            if (identity != null) {
                if (!profile.profileImageUrl.isNullOrBlank()) {
                    preferences[PreferencesKeys.PROFILE_IMAGE_URL] = profile.profileImageUrl
                } else {
                    preferences.remove(PreferencesKeys.PROFILE_IMAGE_URL)
                }
                if (!profile.customProfileImageUrl.isNullOrBlank()) {
                    preferences[PreferencesKeys.CUSTOM_PROFILE_IMAGE_URL] = profile.customProfileImageUrl
                } else {
                    preferences.remove(PreferencesKeys.CUSTOM_PROFILE_IMAGE_URL)
                }
                preferences[PreferencesKeys.HAS_RESET_TO_ADMIN_DEFAULT] = profile.hasResetToAdminDefault
            } else {
                preferences.remove(PreferencesKeys.PROFILE_IMAGE_URL)
                preferences.remove(PreferencesKeys.CUSTOM_PROFILE_IMAGE_URL)
                preferences.remove(PreferencesKeys.HAS_RESET_TO_ADMIN_DEFAULT)
            }
        }
    }

    suspend fun clearUser() {
        context.userMetadataPreferences.edit { preferences ->
            preferences.clear()
        }
    }
}
