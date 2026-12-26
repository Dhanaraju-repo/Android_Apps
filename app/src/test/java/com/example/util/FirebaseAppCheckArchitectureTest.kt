package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class FirebaseAppCheckArchitectureTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        resetAppCheckStateForTesting()
    }

    @Test
    fun shouldInstallAppCheckOnlyForShardFirebaseApps() {
        assertTrue(shouldInstallAppCheckForFirebaseApp(FirebaseApp.DEFAULT_APP_NAME))
        assertTrue(shouldInstallAppCheckForFirebaseApp("shard-android-apps-002"))
        assertFalse(shouldInstallAppCheckForFirebaseApp(CentralIdentityAuthManager.APP_NAME))
    }

    @Test
    fun centralIdentityAuthInitializesWithoutAppCheckOrTenant() {
        val centralAuth = CentralIdentityAuthManager.getAuth(context)

        assertEquals(CentralIdentityAuthManager.APP_NAME, centralAuth.app.name)
        assertEquals(CentralIdentityAuthManager.PROJECT_ID, centralAuth.app.options.projectId)
        assertNull(centralAuth.tenantId)
        assertFalse(
            "App Check must NOT be installed by CentralIdentityAuthManager",
            isAppCheckConfiguredForTesting(CentralIdentityAuthManager.APP_NAME)
        )
    }

    @Test
    fun configureAppCheckInstallsOnDefaultShardAndSkipsCentralIdentity() {
        val shardApp = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("android-apps-002")
                    .setApplicationId("1:650263476433:android:0123456789abcdef")
                    .setApiKey("AIzaSyTestShardKeyForUnitTestsOnly0001")
                    .build()
            )
        val centralAuth = CentralIdentityAuthManager.getAuth(context)

        configureAppCheck(context)

        assertTrue(
            "Default shard FirebaseApp must keep App Check initialized",
            isAppCheckConfiguredForTesting(shardApp.name)
        )
        assertFalse(
            "Central identity FirebaseApp must NOT install App Check",
            isAppCheckConfiguredForTesting(centralAuth.app.name)
        )
        assertTrue(
            "Central identity FirebaseApp must be explicitly recorded as skipped",
            isAppCheckSkippedForTesting(centralAuth.app.name)
        )
    }

    @Test
    fun directInstallAppCheckOnCentralIdentityAppIsBlocked() {
        val centralAuth = CentralIdentityAuthManager.getAuth(context)

        installAppCheckOnFirebaseApp(context, centralAuth.app)

        assertFalse(isAppCheckConfiguredForTesting(CentralIdentityAuthManager.APP_NAME))
        assertTrue(isAppCheckSkippedForTesting(CentralIdentityAuthManager.APP_NAME))
    }

    @Test
    fun secondaryShardAppStillReceivesAppCheck() {
        val shardName = "shard-003-test"
        val shardApp = FirebaseApp.getApps(context).firstOrNull { it.name == shardName }
            ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("android-apps-003")
                    .setApplicationId("1:365956249180:android:0123456789abcdef")
                    .setApiKey("AIzaSyTestShardKeyForUnitTestsOnly0002")
                    .build(),
                shardName
            )

        installAppCheckOnFirebaseApp(context, shardApp)

        assertTrue(isAppCheckConfiguredForTesting(shardName))
        assertFalse(isAppCheckSkippedForTesting(shardName))
    }
}
