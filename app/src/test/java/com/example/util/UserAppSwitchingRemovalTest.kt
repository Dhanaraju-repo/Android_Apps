package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UserAppSwitchingRemovalTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.setAppContext(context)
        AdminSessionManager.setAdminLoggedIn(context, false)
        SampleData.isInAdminPortalState.value = false
        SampleData.currentActiveAppId.value = "andhra-pradesh-appsc-group-2"
        MultilingualExamManager.setActiveExam(null, "APPSC_GROUP_2")
    }

    @Test
    fun regularUserCannotSwitchAppInSampleData() {
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertEquals("andhra-pradesh-appsc-group-2", SampleData.currentActiveAppId.value)

        // Attempting to switch app as a non-admin user
        SampleData.setActiveApp("andhra-pradesh-ap-dsc", preserveAdminSession = false)

        // Must remain locked to APPSC Group 2
        assertEquals(
            "Non-admin user must not be able to switch apps",
            "andhra-pradesh-appsc-group-2",
            SampleData.currentActiveAppId.value
        )
    }

    @Test
    fun adminCanSwitchAppInSampleDataWhenInAdminPortal() {
        AdminSessionManager.setAdminLoggedIn(context, true)
        SampleData.isInAdminPortalState.value = true

        SampleData.setActiveApp("andhra-pradesh-ap-dsc", preserveAdminSession = true)

        assertEquals("andhra-pradesh-ap-dsc", SampleData.currentActiveAppId.value)
    }

    @Test
    fun regularUserCannotSwitchExamInMultilingualExamManager() {
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertEquals("APPSC_GROUP_2", MultilingualExamManager.activeExamId.value)

        // Attempting to switch exam with non-admin context
        MultilingualExamManager.setActiveExam(context, "AP_DSC")

        // Must remain locked to APPSC_GROUP_2
        assertEquals(
            "Non-admin user must remain locked to their assigned examination",
            "APPSC_GROUP_2",
            MultilingualExamManager.activeExamId.value
        )
    }

    @Test
    fun regularUserCanStillSwitchLanguagePreferencesWithinAssignedExam() {
        // Switching preferred language (e.g. English <-> Telugu) remains available
        MultilingualExamManager.setSelectedLanguage(context, "en", "APPSC_GROUP_2")
        assertEquals("en", MultilingualExamManager.selectedLanguageCode.value)

        MultilingualExamManager.setSelectedLanguage(context, "te", "APPSC_GROUP_2")
        assertEquals("te", MultilingualExamManager.selectedLanguageCode.value)
    }
}
