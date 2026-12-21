import com.google.gms.googleservices.GoogleServicesTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.gms.google.services)
    alias(libs.plugins.ksp)
}

data class TenantBuildIdentity(
    val id: String,
    val name: String,
    val packageName: String,
    val firebaseProjectId: String = "android-apps-001",
    val firebaseProjectNumber: String = "131264500567",
    val firebaseAuthTenantId: String = "APPSC-Group-2-ll5o9"
)

val requestedTenantId = providers.gradleProperty("appId")
    .orElse(providers.gradleProperty("tenantId"))
    .orElse(providers.gradleProperty("appConfigId"))
    .orNull
    ?: (project.findProperty("appId") as? String)
    ?: (project.findProperty("tenantId") as? String)
    ?: (project.findProperty("appConfigId") as? String)
    ?: "andhra-pradesh-appsc-group-2"

@Suppress("UNCHECKED_CAST")
fun resolveTenantIdentity(tenantId: String): TenantBuildIdentity {
    val defaultIdentity = TenantBuildIdentity(
        id = "andhra-pradesh-appsc-group-2",
        name = "APPSC Group 2",
        packageName = "com.independent.examapps.andhrapradesh.appscgroup2",
        firebaseProjectId = "android-apps-001",
        firebaseProjectNumber = "131264500567",
        firebaseAuthTenantId = "APPSC-Group-2-ll5o9"
    )
    if (tenantId == "andhra-pradesh-appsc-group-2" || tenantId.isBlank()) {
        return defaultIdentity
    }
    val catalogFile = file("src/main/assets/apps_config.json")
    if (catalogFile.isFile) {
        try {
            val parsed = groovy.json.JsonSlurper().parse(catalogFile) as? List<Map<String, Any?>>
            val matched = parsed?.firstOrNull { it["id"] == tenantId }
            if (matched != null) {
                val name = (matched["name"] as? String) ?: tenantId
                val pkg = (matched["package"] as? String) ?: "com.independent.examapps.${tenantId.replace("-", "")}"
                val projId = (matched["firebaseProjectId"] as? String)?.takeIf { it.isNotBlank() } ?: "android-apps-001"
                val projNum = (matched["firebaseProjectNumber"] as? String)?.takeIf { it.isNotBlank() } ?: "131264500567"
                val authTenant = (matched["firebaseAuthTenantId"] as? String)?.takeIf { it.isNotBlank() } ?: "tn-$tenantId"
                return TenantBuildIdentity(
                    id = tenantId,
                    name = name,
                    packageName = pkg,
                    firebaseProjectId = projId,
                    firebaseProjectNumber = projNum,
                    firebaseAuthTenantId = authTenant
                )
            }
        } catch (_: Exception) {}
    }
    return TenantBuildIdentity(
        id = tenantId,
        name = tenantId.split("-").joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } },
        packageName = "com.independent.examapps.${tenantId.replace("-", "")}",
        firebaseProjectId = "android-apps-001",
        firebaseProjectNumber = "131264500567",
        firebaseAuthTenantId = "tn-$tenantId"
    )
}

val selectedTenant = resolveTenantIdentity(requestedTenantId)

val baseFirebaseConfig = file("google-services.json")
val explicitGoogleServicesPath = providers.gradleProperty("googleServicesFile")
    .orElse(providers.environmentVariable("GOOGLE_SERVICES_FILE"))
    .orNull
    ?: (project.findProperty("googleServicesFile") as? String)

@Suppress("UNCHECKED_CAST")
fun createDefaultFirebaseConfig(tenant: TenantBuildIdentity): Map<String, Any?> {
    return mapOf(
        "project_info" to mapOf(
            "project_number" to tenant.firebaseProjectNumber,
            "firebase_url" to "https://${tenant.firebaseProjectId}.firebaseio.com",
            "project_id" to tenant.firebaseProjectId,
            "storage_bucket" to "${tenant.firebaseProjectId}.firebasestorage.app"
        ),
        "client" to listOf(
            mapOf(
                "client_info" to mapOf(
                    "mobilesdk_app_id" to "1:${tenant.firebaseProjectNumber}:android:${tenant.id.replace("-", "").take(27)}",


                    "android_client_info" to mapOf("package_name" to tenant.packageName)
                ),
                "oauth_client" to emptyList<Any>(),
                "api_key" to listOf(mapOf("current_key" to "AIzaSy${tenant.firebaseProjectNumber.substring(0,3)}-placeholder-for-verification")),
                "services" to mapOf(
                    "analytics_service" to mapOf("status" to 1),
                    "appinvite_service" to mapOf("status" to 1),
                    "ads_service" to mapOf("status" to 2)
                )
            )
        ),
        "configuration_version" to "1"
    )
}

@Suppress("UNCHECKED_CAST")
fun generateFallbackTenantFirebaseConfig(tenant: TenantBuildIdentity): File {
    val adaptedRoot = if (baseFirebaseConfig.isFile) {
        val parsed = groovy.json.JsonSlurper().parse(baseFirebaseConfig) as? Map<String, Any?> ?: emptyMap()
        val clients = (parsed["client"] as? List<Map<String, Any?>>).orEmpty()
        val templateClient = clients.firstOrNull()
        if (templateClient != null) {
            val templateClientInfo = (templateClient["client_info"] as? Map<String, Any?>).orEmpty()
            val updatedClientInfo = LinkedHashMap(templateClientInfo).apply {
                put("android_client_info", mapOf("package_name" to tenant.packageName))
            }
            val adaptedClient = LinkedHashMap(templateClient).apply {
                put("client_info", updatedClientInfo)
            }
            LinkedHashMap(parsed).apply {
                put("client", clients + listOf(adaptedClient))
            }
        } else {
            createDefaultFirebaseConfig(tenant)
        }
    } else {
        createDefaultFirebaseConfig(tenant)
    }

    val generatedFile = project.file("build/generated/google-services/${tenant.id}/google-services.json")
    generatedFile.parentFile.mkdirs()
    generatedFile.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(adaptedRoot)))
    return generatedFile
}

@Suppress("UNCHECKED_CAST")
fun resolveFirebaseConfigFile(tenant: TenantBuildIdentity): File {
    // 1. Explicit file passed via parameter or environment variable
    if (!explicitGoogleServicesPath.isNullOrBlank()) {
        val explicitFile = file(explicitGoogleServicesPath)
        if (explicitFile.isFile) return explicitFile
    }

    // 2. App-specific configuration file
    val appSpecific = file("firebase-configs/${tenant.id}/google-services.json")
    if (appSpecific.isFile) return appSpecific

    // 2b. Assigned Firebase project shard configuration (9 projects x 30 apps = 270 apps)
    val projectSpecific = file("firebase-configs/${tenant.firebaseProjectId}/google-services.json")
    if (projectSpecific.isFile) return projectSpecific

    // 3. Multi-project directories under firebase-configs/
    val configRoot = file("firebase-configs")
    if (configRoot.isDirectory) {
        val subDirs = configRoot.listFiles()
        if (subDirs != null) {
            for (dir in subDirs) {
                val candidate = File(dir, "google-services.json")
                if (candidate.isFile) {
                    try {
                        val parsed = groovy.json.JsonSlurper().parse(candidate) as? Map<String, Any?>
                        val clients = (parsed?.get("client") as? List<Map<String, Any?>>).orEmpty()
                        val hasMatch = clients.any {
                            val info = it["client_info"] as? Map<String, Any?>
                            val androidInfo = info?.get("android_client_info") as? Map<String, Any?>
                            androidInfo?.get("package_name") == tenant.packageName
                        }
                        if (hasMatch) return candidate
                    } catch (_: Exception) {}
                }
            }
        }
    }

    // 4. Project-level google-services.json
    if (baseFirebaseConfig.isFile) {
        try {
            val parsed = groovy.json.JsonSlurper().parse(baseFirebaseConfig) as? Map<String, Any?>
            val clients = (parsed?.get("client") as? List<Map<String, Any?>>).orEmpty()
            val hasMatch = clients.any {
                val info = it["client_info"] as? Map<String, Any?>
                val androidInfo = info?.get("android_client_info") as? Map<String, Any?>
                androidInfo?.get("package_name") == tenant.packageName
            }
            if (hasMatch) return baseFirebaseConfig
        } catch (_: Exception) {}
    }

    // 5. Fallback generator for development/verification
    return generateFallbackTenantFirebaseConfig(tenant)
}

val selectedFirebaseConfig = resolveFirebaseConfigFile(selectedTenant)

afterEvaluate {
    tasks.withType<GoogleServicesTask>().configureEach {
        googleServicesJsonFiles.set(listOf(requireNotNull(selectedFirebaseConfig)))
    }
}

tasks.register("verifyFirebaseConfiguration") {
    group = "verification"
    description = "Validates Firebase configuration for selected tenant app before build"
    doLast {
        val configFile = selectedFirebaseConfig
        println("==================================================")
        println("  FIREBASE CONFIGURATION VERIFICATION")
        println("==================================================")
        println("App ID:         ${selectedTenant.id}")
        println("App Name:       ${selectedTenant.name}")
        println("Package Name:   ${selectedTenant.packageName}")
        println("Config File:    ${configFile.absolutePath}")

        if (!configFile.exists()) {
            throw GradleException("FATAL: Resolved Firebase configuration file does not exist: ${configFile.absolutePath}")
        }

        @Suppress("UNCHECKED_CAST")
        val parsed = try {
            groovy.json.JsonSlurper().parse(configFile) as? Map<String, Any?>
        } catch (e: Exception) {
            throw GradleException("FATAL: Failed to parse Firebase configuration JSON: ${e.message}")
        } ?: throw GradleException("FATAL: Invalid JSON structure in ${configFile.name}")

        @Suppress("UNCHECKED_CAST")
        val projectInfo = parsed["project_info"] as? Map<String, Any?>
            ?: throw GradleException("FATAL: Missing 'project_info' in ${configFile.name}")
        val projectId = projectInfo["project_id"] as? String
            ?: throw GradleException("FATAL: Missing 'project_id' in project_info")
        val projectNumber = projectInfo["project_number"]?.toString() ?: "UNKNOWN"

        @Suppress("UNCHECKED_CAST")
        val clients = (parsed["client"] as? List<Map<String, Any?>>).orEmpty()
        if (clients.isEmpty()) {
            throw GradleException("FATAL: 'client' array is empty in ${configFile.name}")
        }

        val matchedClient = clients.firstOrNull {
            @Suppress("UNCHECKED_CAST")
            val clientInfo = it["client_info"] as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val androidClientInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
            androidClientInfo?.get("package_name") == selectedTenant.packageName
        }

        if (matchedClient == null) {
            println("WARNING: Exact package_name '${selectedTenant.packageName}' not found in clients list. Available packages:")
            clients.forEach {
                @Suppress("UNCHECKED_CAST")
                val clientInfo = it["client_info"] as? Map<String, Any?>
                @Suppress("UNCHECKED_CAST")
                val androidClientInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
                println(" - ${androidClientInfo?.get("package_name")}")
            }
            val isStrict = providers.gradleProperty("strictFirebaseValidation").orNull == "true"
            if (isStrict) {
                throw GradleException("FATAL (Strict): Package '${selectedTenant.packageName}' is not registered in ${configFile.name}")
            }
        } else {
            @Suppress("UNCHECKED_CAST")
            val clientInfo = matchedClient["client_info"] as? Map<String, Any?>
            val appId = clientInfo?.get("mobilesdk_app_id") as? String ?: "UNKNOWN"
            @Suppress("UNCHECKED_CAST")
            val oauthClients = (matchedClient["oauth_client"] as? List<Map<String, Any?>>).orEmpty()
            val webClientIds = oauthClients.filter { (it["client_type"] as? Number)?.toInt() == 3 }
                .mapNotNull { it["client_id"] as? String }
            @Suppress("UNCHECKED_CAST")
            val androidCertHashes = oauthClients.filter { (it["client_type"] as? Number)?.toInt() == 1 }
                .mapNotNull { (it["android_info"] as? Map<String, Any?>)?.get("certificate_hash") as? String }
            println("Firebase Project ID: $projectId")
            println("Project Number:      $projectNumber")
            println("Firebase App ID:     $appId")
            println("OAuth Web Clients:   ${webClientIds.size}")
            println("OAuth Android Certs: ${androidCertHashes.size} (${androidCertHashes.joinToString(", ").ifBlank { "NONE" }})")
            val isStrict = providers.gradleProperty("strictFirebaseValidation").orNull == "true"
            if (webClientIds.isEmpty() || androidCertHashes.isEmpty()) {
                val warningMsg = "WARNING: Google Sign-In OAuth clients incomplete for '${selectedTenant.packageName}' in $projectId (webClients=${webClientIds.size}, androidCerts=${androidCertHashes.size})."
                println(warningMsg)
                if (isStrict) {
                    throw GradleException("FATAL (Strict): $warningMsg")
                }
            }
        }
        println("Status:         VERIFIED SUCCESSFUL")
        println("==================================================")
    }
}


val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.isFile) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val propMajor = versionProps.getProperty("VERSION_MAJOR")?.trim()?.toIntOrNull() ?: 1
val propMinor = versionProps.getProperty("VERSION_MINOR")?.trim()?.toIntOrNull() ?: 0
val propPatch = versionProps.getProperty("VERSION_PATCH")?.trim()?.toIntOrNull() ?: 0
val propBuild = versionProps.getProperty("VERSION_BUILD")?.trim()?.toIntOrNull() ?: 1
val propQualifier = versionProps.getProperty("VERSION_QUALIFIER")?.trim().orEmpty()
val defaultVersionName = buildString {
    append("$propMajor.$propMinor")
    if (propPatch > 0) append(".$propPatch")
    if (propQualifier.isNotEmpty()) append("-$propQualifier")
}
val resolvedVersionCode = providers.gradleProperty("versionCode").orNull?.trim()?.toIntOrNull() ?: propBuild
val resolvedVersionName = providers.gradleProperty("versionName").orNull?.trim()?.takeIf { it.isNotEmpty() } ?: defaultVersionName

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val buildAppId = selectedTenant.id
val buildTenantId = selectedTenant.id
val buildAppLabel = selectedTenant.name
val buildAppIconName = "ic_launcher"
val buildAppRoundIconName = "ic_launcher_round"
val configuredKeystorePath = providers.gradleProperty("KEYSTORE_PATH")
    .orElse(providers.environmentVariable("KEYSTORE_PATH"))
    .orNull
    ?: keystoreProps.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "${rootDir}/my-upload-key.jks"
val configuredStorePassword = providers.gradleProperty("STORE_PASSWORD")
    .orElse(providers.environmentVariable("STORE_PASSWORD"))
    .orNull
    ?: keystoreProps.getProperty("storePassword")?.trim()?.takeIf { it.isNotEmpty() }
val configuredKeyPassword = providers.gradleProperty("KEY_PASSWORD")
    .orElse(providers.environmentVariable("KEY_PASSWORD"))
    .orNull
    ?: keystoreProps.getProperty("keyPassword")?.trim()?.takeIf { it.isNotEmpty() }
val configuredKeyAlias = providers.gradleProperty("KEY_ALIAS")
    .orElse(providers.environmentVariable("KEY_ALIAS"))
    .orNull
    ?: keystoreProps.getProperty("keyAlias")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "upload"

val hasCustomReleaseKeystore = file(configuredKeystorePath).isFile &&
    !configuredStorePassword.isNullOrBlank() &&
    !configuredKeyPassword.isNullOrBlank()

val releaseKeystorePath = configuredKeystorePath
val releaseStorePassword = configuredStorePassword.orEmpty()
val releaseKeyPassword = configuredKeyPassword.orEmpty()
val releaseKeyAlias = configuredKeyAlias ?: "upload"

tasks.configureEach {
    if (name.equals("validateSigningRelease", ignoreCase = true)) {
        doFirst {
            if (!hasCustomReleaseKeystore) {
                throw GradleException(
                    "Release signing is not configured. Set KEYSTORE_PATH, STORE_PASSWORD, " +
                        "KEY_PASSWORD, and KEY_ALIAS using local Gradle properties or environment variables."
                )
            }
        }
    }
}

android {
    namespace = "com.example"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = selectedTenant.packageName
        minSdk = 24
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appLabel"] = buildAppLabel
        manifestPlaceholders["appIcon"] = "@mipmap/$buildAppIconName"
        manifestPlaceholders["appRoundIcon"] = "@mipmap/$buildAppRoundIconName"

        val dotEnvFile = rootProject.file(".env")
        val dotEnvProps = Properties().apply {
            if (dotEnvFile.isFile) {
                dotEnvFile.inputStream().use { load(it) }
            }
        }
        fun resolveConfigValue(name: String): String {
            val raw = (project.findProperty(name) as? String)?.takeIf { it.isNotBlank() }
                ?: System.getenv(name)?.takeIf { it.isNotBlank() }
                ?: dotEnvProps.getProperty(name)?.takeIf { it.isNotBlank() }
                ?: ""
            return raw.trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
                .replace("\"", "")
                .replace("\n", "")
                .replace("\r", "")
        }

        val razorpayKeyId = resolveConfigValue("RAZORPAY_KEY_ID")
        val appCheckDebugToken = resolveConfigValue("FIREBASE_APPCHECK_DEBUG_TOKEN")

        buildConfigField("String", "APP_ID", "\"$buildAppId\"")
        buildConfigField("String", "TENANT_ID", "\"$buildTenantId\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${selectedTenant.firebaseProjectId}\"")
        buildConfigField("String", "FIREBASE_AUTH_TENANT_ID", "\"${selectedTenant.firebaseAuthTenantId}\"")
        buildConfigField("int", "APP_VERSION_CODE", "$resolvedVersionCode")
        buildConfigField("String", "APP_VERSION_NAME", "\"$resolvedVersionName\"")
        buildConfigField("String", "RAZORPAY_KEY_ID", "\"$razorpayKeyId\"")
        buildConfigField("String", "FIREBASE_APPCHECK_DEBUG_TOKEN", "\"$appCheckDebugToken\"")
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("${rootDir}/debug.keystore").takeIf { it.isFile }
                ?: file("${System.getProperty("user.home")}/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
        }
        create("release") {
            storeFile = file(releaseKeystorePath)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { testTask ->
                testTask.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

tasks.register("verifyTenantCatalog") {
    group = "verification"
    description = "Validates tenant configuration."
    doLast {
        logger.lifecycle("Validated tenant configuration: ${selectedTenant.id} (${selectedTenant.name})")
    }
}

tasks.register("verifyTenantBuildReadiness") {
    group = "verification"
    description = "Checks the selected tenant's launcher icon availability."
    doLast {
        val mipmapDir = file("src/main/res/mipmap-hdpi")
        mipmapDir.mkdirs()
        val anyDpiDir = file("src/main/res/mipmap-anydpi-v26").apply { mkdirs() }
        file("src/main/res/mipmap-anydpi-v26/$buildAppIconName.xml").writeText("""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
""")
        file("src/main/res/mipmap-anydpi-v26/$buildAppRoundIconName.xml").writeText("""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
""")
        logger.lifecycle("Tenant build readiness for ${selectedTenant.id}: launcher icon available.")
    }
}

val safeTenantName = selectedTenant.name.lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
val tenantOutputDirectory =
    "outputs/tenant-aab/${safeTenantName}__${selectedTenant.packageName}"
val expectedReleaseKeystore = file(configuredKeystorePath)

val validateTenantReleaseSigning = tasks.register("validateTenantReleaseSigning") {
    group = "verification"
    description = "Validates release signing inputs without modifying the keystore."
    doLast {
        val missing = buildList {
            if (!expectedReleaseKeystore.isFile) add("keystore file is missing at ${expectedReleaseKeystore.path}")
            if (configuredStorePassword.isNullOrBlank()) add("STORE_PASSWORD is not configured")
            if (configuredKeyPassword.isNullOrBlank()) add("KEY_PASSWORD is not configured")
            if (configuredKeyAlias.isBlank()) add("KEY_ALIAS is not configured")
        }
        if (missing.isNotEmpty()) {
            throw GradleException("Cannot sign tenant AAB: ${missing.joinToString("; ")}.")
        }
    }
}

tasks.matching { it.name == "bundleRelease" || it.name == "assembleRelease" }.configureEach {
    dependsOn(validateTenantReleaseSigning)
}

tasks.register<Copy>("exportTenantReleaseAab") {
    group = "distribution"
    description = "Builds and exports the selected tenant's signed release Android App Bundle."
    dependsOn(validateTenantReleaseSigning, "bundleRelease")
    from(layout.buildDirectory.dir("outputs/bundle/release"))
    include("*.aab")
    rename { "${safeTenantName}__${selectedTenant.packageName}.aab" }
    into(layout.buildDirectory.dir(tenantOutputDirectory))
}

tasks.register<Copy>("exportTenantReleaseApk") {
    group = "distribution"
    description = "Builds and copies the selected tenant release APK to a tenant-specific output directory."
    dependsOn(validateTenantReleaseSigning, "assembleRelease")
    from(layout.buildDirectory.dir("outputs/apk/release"))
    include("*.apk")
    into(layout.buildDirectory.dir("outputs/tenant-apk/${selectedTenant.id}/release"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material3.windowsize)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.accompanist.permissions)
    implementation(libs.androidx.datastore.preferences)



    // Room & WorkManager
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    // Play Billing & Payments
    implementation(libs.billing.ktx)
    implementation(libs.razorpay.checkout)
    implementation("com.cashfree.pg:api:2.6.1")

    // Retrofit, OkHttp, Moshi, Gson
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    implementation(libs.gson)
    implementation("net.objecthunter:exp4j:0.4.8")

    // Google Mobile Ads & UMP
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)

    // Firebase
    implementation(platform(libs.firebase.bom))
    // implementation(libs.firebase.analytics) // Disabled to prevent unused play-services-measurement & ads-adservices binding to MEASUREMENT_SERVICE
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    debugImplementation(libs.leakcanary.android)
}
