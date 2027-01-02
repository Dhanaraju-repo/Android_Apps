package com.example.util

import com.example.model.AppTenantModel
import com.example.model.UserProfileModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppProfilePicturePriorityTest {

    private fun testProfile(
        name: String = "Candidate",
        targetAppId: String = "appsc_group_2_english",
        profileImageUrl: String? = null,
        customProfileImageUrl: String? = null,
        hasResetToAdminDefault: Boolean = false
    ) = UserProfileModel(
        name = name,
        email = "candidate@example.com",
        phone = "9876543210",
        targetExam = "APPSC Group 2",
        targetAppId = targetAppId,
        preferredLanguage = "English",
        dailyGoalQuestions = 30,
        streakDays = 0,
        isProSubscribed = false,
        proPlanName = "",
        profileImageUrl = profileImageUrl,
        customProfileImageUrl = customProfileImageUrl,
        hasResetToAdminDefault = hasResetToAdminDefault
    )

    private fun testApp(
        id: String,
        name: String,
        defaultProfileImageUrl: String = ""
    ) = AppTenantModel(
        id = id,
        name = name,
        shortName = name.take(4),
        category = "Competitive Exams",
        examName = name,
        defaultProfileImageUrl = defaultProfileImageUrl
    )

    @Test
    fun userCustomPictureTakesPriorityOverAdminDefaultAndLegacyPhoto() {
        val profile = testProfile(
            profileImageUrl = "https://lh3.googleusercontent.com/a/google-avatar",
            customProfileImageUrl = "https://cdn.example.com/apps/appsc_group_2_english/users/u1/profile_100.png",
            hasResetToAdminDefault = false
        )

        val resolved = profile.resolveEffectiveProfileImageUrl(
            adminDefaultUrl = "https://cdn.example.com/apps/appsc_group_2_english/default_profile/default_200.png"
        )

        assertEquals(
            "https://cdn.example.com/apps/appsc_group_2_english/users/u1/profile_100.png",
            resolved
        )
    }

    @Test
    fun newUserWithoutCustomPictureReceivesAppAdminDefault() {
        val profile = testProfile(
            name = "New User",
            profileImageUrl = "",
            customProfileImageUrl = null,
            hasResetToAdminDefault = false
        )

        val firstDefault = "https://cdn.example.com/apps/app_a/default_profile/default_1.jpg"
        assertEquals(firstDefault, profile.resolveEffectiveProfileImageUrl(firstDefault))

        // Admin updates default -> user without custom override sees updated default immediately
        val updatedDefault = "https://cdn.example.com/apps/app_a/default_profile/default_2.jpg"
        assertEquals(updatedDefault, profile.resolveEffectiveProfileImageUrl(updatedDefault))
    }

    @Test
    fun resetToAdminDefaultClearsCustomAndNeverFallsBackToStaleGooglePhoto() {
        val resetProfile = testProfile(
            name = "Reset User",
            profileImageUrl = "https://lh3.googleusercontent.com/a/old-google-photo",
            customProfileImageUrl = null,
            hasResetToAdminDefault = true
        )

        val appDefault = "https://cdn.example.com/apps/app_a/default_profile/default_5.webp"
        assertEquals(appDefault, resetProfile.resolveEffectiveProfileImageUrl(appDefault))

        // When the app has no Admin default configured, reset clears avatar cleanly instead of reverting to legacy photo
        assertNull(resetProfile.resolveEffectiveProfileImageUrl(""))
        assertNull(resetProfile.resolveEffectiveProfileImageUrl(null))
    }

    @Test
    fun adminDefaultProfileImageIsIsolatedPerAppTenantModel() {
        val appA = testApp(
            id = "appsc_group_2_english",
            name = "APPSC Group 2",
            defaultProfileImageUrl = "https://cdn.example.com/apps/appsc_group_2_english/default_profile/default_1.png"
        )
        val appB = testApp(
            id = "tspsc_group_2_english",
            name = "TSPSC Group 2",
            defaultProfileImageUrl = ""
        )

        val userInAppA = testProfile(targetAppId = appA.id)
        val userInAppB = testProfile(targetAppId = appB.id)

        assertEquals(
            appA.defaultProfileImageUrl,
            userInAppA.resolveEffectiveProfileImageUrl(appA.defaultProfileImageUrl)
        )
        assertNull(
            userInAppB.resolveEffectiveProfileImageUrl(appB.defaultProfileImageUrl)
        )
    }
}
