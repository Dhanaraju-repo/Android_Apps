import com.google.gms.googleservices.GoogleServicesTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.tasks.Copy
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
val googlePlayPlanIds = listOf("1_month", "3_months", "6_months", "12_months")
val googlePlayBillingManifestFile = rootProject.file("config/google-play-billing.json")
if (!googlePlayBillingManifestFile.isFile) {
    throw GradleException(
        "Google Play billing manifest is missing: ${googlePlayBillingManifestFile.absolutePath}"
    )
}

val googlePlayBillingManifest = try {
    groovy.json.JsonSlurper().parse(googlePlayBillingManifestFile) as? Map<*, *>
        ?: throw GradleException("Google Play billing manifest must be a JSON object.")
} catch (exception: Exception) {
    throw GradleException("Unable to parse Google Play billing manifest.", exception)
}
if (googlePlayBillingManifest["schemaVersion"] != 1) {
    throw GradleException("Unsupported Google Play billing manifest schemaVersion.")
}

val appCatalogFile = file("src/main/assets/apps_config.json")
val appCatalog = try {
    groovy.json.JsonSlurper().parse(appCatalogFile) as? List<*>
        ?: throw GradleException("App catalog must be a JSON array.")
} catch (exception: Exception) {
    throw GradleException("Unable to parse the app catalog for billing validation.", exception)
}
val expectedBillingPackages = linkedMapOf<String, String>()
appCatalog.forEachIndexed { index, value ->
    val app = value as? Map<*, *>
        ?: throw GradleException("App catalog entry $index is not a JSON object.")
    val appId = app["id"] as? String
        ?: throw GradleException("App catalog entry $index is missing its app ID.")
    val packageName = app["package"] as? String
        ?: throw GradleException("App catalog entry '$appId' is missing its package name.")
    if (expectedBillingPackages.put(appId, packageName) != null) {
        throw GradleException("App catalog contains duplicate app ID '$appId'.")
    }
}

val rawGooglePlayBillingApps = googlePlayBillingManifest["apps"] as? Map<*, *>
    ?: throw GradleException("Google Play billing manifest is missing its 'apps' object.")
val googlePlayBillingApps = linkedMapOf<String, Map<*, *>>()
rawGooglePlayBillingApps.forEach { (rawAppId, rawAppConfig) ->
    val appId = rawAppId as? String
        ?: throw GradleException("Google Play billing manifest contains a non-string app ID.")
    val appConfig = rawAppConfig as? Map<*, *>
        ?: throw GradleException("Billing configuration for '$appId' must be a JSON object.")
    val packageName = appConfig["packageName"] as? String
        ?: throw GradleException("Billing configuration for '$appId' is missing packageName.")
    val expectedPackage = expectedBillingPackages[appId]
        ?: throw GradleException("Billing manifest contains unregistered app '$appId'.")
    if (packageName != expectedPackage) {
        throw GradleException(
            "Billing package mismatch for '$appId': expected '$expectedPackage', found '$packageName'."
        )
    }

    val plans = appConfig["plans"] as? Map<*, *>
        ?: throw GradleException("Billing configuration for '$appId' is missing its plans object.")
    plans.forEach { (rawPlanId, rawPlanConfig) ->
        val planId = rawPlanId as? String
            ?: throw GradleException("Billing configuration for '$appId' contains a non-string plan ID.")
        if (planId.isBlank()) {
            throw GradleException("Billing configuration for '$appId' contains an empty plan ID.")
        }
        val planConfig = rawPlanConfig as? Map<*, *>
            ?: throw GradleException("Billing configuration for '$appId' plan '$planId' must be an object.")
        listOf("productId", "basePlanId").forEach { field ->
            if (planConfig[field] !is String) {
                throw GradleException(
                    "Billing configuration for '$appId' plan '$planId' is missing string field '$field'."
                )
            }
        }
    }
    googlePlayPlanIds.forEach { planId ->
        if (planId !in plans) {
            throw GradleException("Billing configuration for '$appId' is missing plan '$planId'.")
        }
    }
    googlePlayBillingApps[appId] = appConfig
}
if (googlePlayBillingApps.keys != expectedBillingPackages.keys) {
    val missing = expectedBillingPackages.keys - googlePlayBillingApps.keys
    throw GradleException(
        "Google Play billing manifest must contain every registered app. Missing: ${missing.joinToString()}."
    )
}

val selectedGooglePlayBillingApp = googlePlayBillingApps[selectedTenant.id]
    ?: throw GradleException("No Google Play billing configuration exists for '${selectedTenant.id}'.")
val selectedGooglePlayBillingPackage = selectedGooglePlayBillingApp["packageName"] as String
if (selectedGooglePlayBillingPackage != selectedTenant.packageName) {
    throw GradleException(
        "Google Play billing package for '${selectedTenant.id}' does not match the selected app package."
    )
}
val configuredGooglePlayBuildOverride = providers.gradleProperty("GOOGLE_PLAY_BILLING_CONFIG_JSON")
    .orElse(providers.environmentVariable("GOOGLE_PLAY_BILLING_CONFIG_JSON"))
    .orNull
    ?.trim()
    .orEmpty()
val effectiveGooglePlayBillingApp = if (configuredGooglePlayBuildOverride.isBlank()) {
    selectedGooglePlayBillingApp
} else {
    val override = try {
        groovy.json.JsonSlurper().parseText(configuredGooglePlayBuildOverride) as? Map<*, *>
            ?: throw GradleException("GOOGLE_PLAY_BILLING_CONFIG_JSON must be a JSON object.")
    } catch (exception: Exception) {
        throw GradleException("Unable to parse GOOGLE_PLAY_BILLING_CONFIG_JSON.", exception)
    }
    if (override["appId"] != selectedTenant.id) {
        throw GradleException(
            "GOOGLE_PLAY_BILLING_CONFIG_JSON appId must exactly match selected app '${selectedTenant.id}'."
        )
    }
    if (override["packageName"] != selectedTenant.packageName) {
        throw GradleException(
            "GOOGLE_PLAY_BILLING_CONFIG_JSON packageName must exactly match '${selectedTenant.packageName}'."
        )
    }
    val plans = override["plans"] as? Map<*, *>
        ?: throw GradleException("GOOGLE_PLAY_BILLING_CONFIG_JSON is missing its plans object.")
    val missingPlans = googlePlayPlanIds.filter { it !in plans }
    val extraPlans = plans.keys.filter { it !in googlePlayPlanIds }
    if (missingPlans.isNotEmpty() || extraPlans.isNotEmpty()) {
        throw GradleException(
            "GOOGLE_PLAY_BILLING_CONFIG_JSON must contain exactly the supported plans. " +
                "Missing: ${missingPlans.joinToString().ifBlank { "none" }}; " +
                "unsupported: ${extraPlans.joinToString().ifBlank { "none" }}."
        )
    }
    plans.forEach { (rawPlanId, rawPlan) ->
        val planId = rawPlanId as String
        val plan = rawPlan as? Map<*, *>
            ?: throw GradleException("GOOGLE_PLAY_BILLING_CONFIG_JSON plan '$planId' must be an object.")
        listOf("productId", "basePlanId").forEach { field ->
            val value = plan[field] as? String
            if (value.isNullOrBlank() ||
                !value.matches(Regex("[A-Za-z0-9._-]+")) ||
                (value.trim().startsWith("<") && value.trim().endsWith(">"))
            ) {
                throw GradleException(
                    "GOOGLE_PLAY_BILLING_CONFIG_JSON for '${selectedTenant.id}:$planId' " +
                        "requires a valid configured $field; verify it in Play Console before use."
                )
            }
        }
        val offerId = plan["offerId"]
        if (offerId != null && (offerId !is String || (offerId.isNotBlank() &&
                !offerId.matches(Regex("[A-Za-z0-9._-]+"))))
        ) {
            throw GradleException(
                "GOOGLE_PLAY_BILLING_CONFIG_JSON offerId for '${selectedTenant.id}:$planId' must be a string."
            )
        }
    }
    mapOf("packageName" to selectedTenant.packageName, "plans" to plans)
}
val selectedGooglePlayBillingConfig = groovy.json.JsonOutput.toJson(
    mapOf(
        "appId" to selectedTenant.id,
        "packageName" to selectedTenant.packageName,
        "plans" to effectiveGooglePlayBillingApp["plans"]
    )
)

fun unresolvedGooglePlayBillingValues(appId: String, appConfig: Map<*, *>): List<String> {
    val plans = appConfig["plans"] as Map<*, *>
    return plans.flatMap { (rawPlanId, rawPlanConfig) ->
        val planId = rawPlanId as String
        val planConfig = rawPlanConfig as Map<*, *>
        listOf("productId", "basePlanId").mapNotNull { field ->
            val value = (planConfig[field] as? String)?.trim().orEmpty()
            if (value.isBlank() || (value.startsWith("<") && value.endsWith(">"))) {
                "$appId:$planId is missing a verified $field"
            } else {
                null
            }
        }
    }
}

tasks.register("verifyGooglePlayBillingConfiguration") {
    group = "verification"
    description = "Validates verified Product IDs and Base Plan IDs for every registered app."
    doLast {
        val unresolved = googlePlayBillingApps.flatMap { (appId, appConfig) ->
            unresolvedGooglePlayBillingValues(appId, appConfig)
        }
        if (unresolved.isNotEmpty()) {
            val reported = unresolved.take(60)
            val remainingCount = unresolved.size - reported.size
            throw GradleException(
                "Google Play billing configuration has ${unresolved.size} unverified values:\n" +
                    reported.joinToString("\n") { " - $it" } +
                    if (remainingCount > 0) "\n - ... and $remainingCount more." else ""
            )
        }
        logger.lifecycle("Google Play billing configuration is complete for ${googlePlayBillingApps.size} apps.")
    }
}

tasks.register("verifySelectedGooglePlayBillingConfiguration") {
    group = "verification"
    description = "Validates verified Product IDs and Base Plan IDs for the selected app."
    doLast {
        val unresolved = unresolvedGooglePlayBillingValues(selectedTenant.id, effectiveGooglePlayBillingApp)
        if (unresolved.isNotEmpty()) {
            throw GradleException(
                "Google Play billing configuration for '${selectedTenant.id}' is incomplete:\n" +
                    unresolved.joinToString("\n") { " - $it" }
            )
        }
        logger.lifecycle("Google Play billing configuration is complete for '${selectedTenant.id}'.")
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn("verifySelectedGooglePlayBillingConfiguration")
}

val admobAdminRegistryFile = file("admob-configs/admob_registry.json")
val admobAdminAssetsDirectory =
    layout.buildDirectory.dir("generated/admobAdminAssets")
val generateAdMobAdminRegistryAsset = if (
    selectedTenant.id == "andhra-pradesh-appsc-group-2" && admobAdminRegistryFile.isFile
) {
    tasks.register<Copy>("generateAdMobAdminRegistryAsset") {
        from(admobAdminRegistryFile)
        into(admobAdminAssetsDirectory)
        rename { "admob_registry.json" }
    }
} else {
    null
}

val privacyPolicyRegistryFile = rootProject.file("config/privacy-policy-registry.json")
val privacyPolicyAdminAssetsDirectory =
    layout.buildDirectory.dir("generated/privacyPolicyAdminAssets")
val generatePrivacyPolicyAdminRegistryAsset = if (
    selectedTenant.id == "andhra-pradesh-appsc-group-2" && privacyPolicyRegistryFile.isFile
) {
    tasks.register<Copy>("generatePrivacyPolicyAdminRegistryAsset") {
        from(privacyPolicyRegistryFile)
        into(privacyPolicyAdminAssetsDirectory)
        rename { "privacy_policy_registry.json" }
    }
} else {
    null
}

val tenantIconResourceDirectory = file("tenant-icons/${selectedTenant.id}/res")
val defaultTenantIconResourceDirectory = file("tenant-icons/default/res")
val selectedTenantIconResourceDirectory =
    if (tenantIconResourceDirectory.isDirectory) tenantIconResourceDirectory else defaultTenantIconResourceDirectory

val baseFirebaseConfig = file("google-services.json")
val explicitGoogleServicesPath = providers.gradleProperty("googleServicesFile")
    .orElse(providers.environmentVariable("GOOGLE_SERVICES_FILE"))
    .orNull
    ?: (project.findProperty("googleServicesFile") as? String)
val strictFirebaseValidation = providers.gradleProperty("strictFirebaseValidation").orNull == "true"

@Suppress("UNCHECKED_CAST")
fun resolveFirebaseConfigFile(tenant: TenantBuildIdentity): File {
    // 1. Explicit file passed via parameter or environment variable
    if (!explicitGoogleServicesPath.isNullOrBlank()) {
        val explicitFile = when {
            explicitGoogleServicesPath.startsWith("/") ||
                Regex("^[A-Za-z]:[\\\\/]").matches(explicitGoogleServicesPath) ->
                file(explicitGoogleServicesPath)
            rootProject.file(explicitGoogleServicesPath).isFile ->
                rootProject.file(explicitGoogleServicesPath)
            else ->
                project.file(explicitGoogleServicesPath)
        }
        if (explicitFile.isFile) return explicitFile
        if (strictFirebaseValidation) {
            throw GradleException(
                "FATAL (Strict): Required Firebase configuration is missing: ${explicitFile.absolutePath}"
            )
        }
    }

    // 2. Assigned Firebase project configuration
    val projectSpecific = file("firebase-configs/${tenant.firebaseProjectId}/google-services.json")
    if (projectSpecific.isFile) return projectSpecific
    // 2b. App-specific fallback for tenants without an assigned project configuration
    val appSpecific = file("firebase-configs/${tenant.id}/google-services.json")
    if (appSpecific.isFile) return appSpecific
    if (strictFirebaseValidation) {
        throw GradleException(
            "FATAL (Strict): Required Firebase configuration is missing for project " +
                "'${tenant.firebaseProjectId}': ${projectSpecific.absolutePath}"
        )
    }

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

    // 5. Never generate or adapt a fake Firebase configuration.
    throw GradleException(
        "FATAL: No verified google-services.json exists for tenant '${tenant.id}' " +
            "(package '${tenant.packageName}', project '${tenant.firebaseProjectId}'). " +
            "Register the app in Firebase and place its official configuration under " +
            "firebase-configs/${tenant.firebaseProjectId}/google-services.json."
    )
}

val selectedFirebaseConfig = resolveFirebaseConfigFile(selectedTenant)

afterEvaluate {
    tasks.withType<GoogleServicesTask>().configureEach {
        googleServicesJsonFiles.set(listOf(requireNotNull(selectedFirebaseConfig)))
    }
}

tasks.register("verifyFirebaseConfiguration") {
    group = "verification"
    description = "Validates all Firebase project configurations and official app mappings"
    doLast {
        val failures = mutableListOf<String>()
        val expectedProjectIds = (1..9).map { "android-apps-%03d".format(it) }.toSet()
        val retainedPackages = setOf(
            "com.independent.examapps.bihar.bpscteacherrecruitment",
            "com.independent.examapps.odisha.opscgroupb",
            "com.independent.examapps.odisha.ossscamin",
            "com.independent.examapps.odisha.ossscari"
        )
        val expectedAppCount = 264
        fun value(map: Map<*, *>?, key: String): String =
            map?.get(key)?.toString()?.trim().orEmpty()

        fun readJsonObject(configFile: File): Map<*, *>? {
            if (!configFile.isFile) {
                failures += "Required file is missing: ${configFile.absolutePath}"
                return null
            }
            return try {
                groovy.json.JsonSlurper().parse(configFile) as? Map<*, *>
                    ?: run {
                        failures += "Expected a JSON object in ${configFile.absolutePath}"
                        null
                    }
            } catch (e: Exception) {
                failures += "Invalid JSON in ${configFile.absolutePath}: ${e.message}"
                null
            }
        }

        fun parseCsvRecord(record: String): List<String> {
            val fields = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var index = 0
            while (index < record.length) {
                val character = record[index]
                if (quoted) {
                    if (character == '"' && index + 1 < record.length && record[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else if (character == '"') {
                        quoted = false
                    } else {
                        field.append(character)
                    }
                } else {
                    when (character) {
                        '"' -> quoted = true
                        ',' -> {
                            fields += field.toString()
                            field.setLength(0)
                        }
                        else -> field.append(character)
                    }
                }
                index++
            }
            if (quoted) throw GradleException("Unclosed quoted field in app registry CSV")
            fields += field.toString()
            return fields
        }

        val projectsManifest = readJsonObject(rootProject.file("firebase-projects.json"))
        val projectNumbers = mutableMapOf<String, String>()
        if (projectsManifest != null) {
            if (value(projectsManifest, "defaultProject") != "android-apps-001") {
                failures += "firebase-projects.json must keep android-apps-001 as defaultProject"
            }
            val projects = projectsManifest["projects"] as? List<*>
            if (projects == null) {
                failures += "firebase-projects.json is missing its projects array"
            } else {
                if (projects.size != expectedProjectIds.size) {
                    failures += "Expected exactly 9 Firebase projects; found ${projects.size}"
                }
                projects.forEach { item ->
                    val projectEntry = item as? Map<*, *>
                    val projectId = value(projectEntry, "projectId")
                    val projectNumber = value(projectEntry, "projectNumber")
                    if (projectId.isBlank() || projectNumber.isBlank()) {
                        failures += "firebase-projects.json contains an incomplete project entry"
                    } else if (projectNumbers.put(projectId, projectNumber) != null) {
                        failures += "Duplicate project ID in firebase-projects.json: $projectId"
                    }
                }
                if (projectNumbers.keys != expectedProjectIds) {
                    failures += "Firebase project IDs mismatch: missing=${expectedProjectIds - projectNumbers.keys}, " +
                        "unexpected=${projectNumbers.keys - expectedProjectIds}"
                }
                if (projectNumbers.values.toSet().size != projectNumbers.size) {
                    failures += "firebase-projects.json contains duplicate project numbers"
                }
            }
        }

        val registryFile = rootProject.file("docs/registry-audit/final_app_registry_264.csv")
        val registryLines = if (registryFile.isFile) {
            registryFile.readLines(Charsets.UTF_8)
        } else {
            failures += "Official app registry is missing: ${registryFile.absolutePath}"
            emptyList()
        }
        val registryById = linkedMapOf<String, Map<String, String>>()
        if (registryLines.isNotEmpty()) {
            val headers = parseCsvRecord(registryLines.first().removePrefix("\uFEFF")).map { it.trim() }
            val headerIndexes = headers.withIndex().associate { it.value to it.index }
            if (headers.size != headerIndexes.size) failures += "Official app registry contains duplicate CSV headers"
            val requiredHeaders = setOf(
                "app_id", "package_name", "firebase_project_id", "firebase_project_number"
            )
            if (!headerIndexes.keys.containsAll(requiredHeaders)) {
                failures += "Official app registry is missing required columns: ${requiredHeaders - headerIndexes.keys}"
            } else {
                registryLines.drop(1).forEachIndexed { index, line ->
                    if (line.isBlank()) return@forEachIndexed
                    val fields = parseCsvRecord(line)
                    fun column(name: String): String =
                        fields.getOrNull(headerIndexes.getValue(name))?.trim().orEmpty()
                    val row = mapOf(
                        "app_id" to column("app_id"),
                        "package_name" to column("package_name"),
                        "firebase_project_id" to column("firebase_project_id"),
                        "firebase_project_number" to column("firebase_project_number")
                    )
                    val appId = row.getValue("app_id")
                    if (row.values.any { it.isBlank() }) {
                        failures += "Official app registry row ${index + 2} has a blank required value"
                    }
                    if (registryById.put(appId, row) != null) {
                        failures += "Duplicate canonical app ID in official registry: $appId"
                    }
                    val projectId = row.getValue("firebase_project_id")
                    if (projectId !in expectedProjectIds) {
                        failures += "$appId maps to unknown Firebase project '$projectId'"
                    } else if (projectNumbers[projectId] != row.getValue("firebase_project_number")) {
                        failures += "$appId has an incorrect Firebase project number for $projectId"
                    }
                }
            }
        }
        if (registryById.size != expectedAppCount) {
            failures += "Expected exactly $expectedAppCount official registry apps; found ${registryById.size}"
        }
        registryById.values
            .groupingBy { it.getValue("package_name") }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { failures += "Duplicate official package in registry: $it" }

        val appsConfigFile = project.file("src/main/assets/apps_config.json")
        val appsConfig = if (appsConfigFile.isFile) {
            try {
                groovy.json.JsonSlurper().parse(appsConfigFile) as? List<*>
            } catch (e: Exception) {
                failures += "Invalid JSON in ${appsConfigFile.absolutePath}: ${e.message}"
                null
            }
        } else {
            failures += "App catalog is missing: ${appsConfigFile.absolutePath}"
            null
        }
        val assetsById = linkedMapOf<String, Map<*, *>>()
        appsConfig?.forEachIndexed { index, item ->
            val app = item as? Map<*, *>
            if (app == null) {
                failures += "App catalog entry ${index + 1} is not a JSON object"
            } else {
                val appId = value(app, "id")
                if (appId.isBlank() || assetsById.put(appId, app) != null) {
                    failures += "App catalog contains a blank or duplicate canonical app ID: '$appId'"
                }
            }
        }
        if (appsConfig != null && appsConfig.size != expectedAppCount) {
            failures += "Expected exactly $expectedAppCount app catalog entries; found ${appsConfig.size}"
        }
        if (assetsById.keys != registryById.keys) {
            failures += "Registry/app catalog IDs mismatch: registry-only=${registryById.keys - assetsById.keys}, " +
                "catalog-only=${assetsById.keys - registryById.keys}"
        }
        registryById.forEach { (appId, row) ->
            val asset = assetsById[appId] ?: return@forEach
            listOf(
                "package" to row.getValue("package_name"),
                "firebaseProjectId" to row.getValue("firebase_project_id"),
                "firebaseProjectNumber" to row.getValue("firebase_project_number")
            ).filter { (key, expected) -> value(asset, key) != expected }
                .forEach { (key, expected) ->
                    failures += "$appId differs between registry and app catalog for $key (expected '$expected')"
                }
        }

        val officialByPackage = registryById.values.associate {
            it.getValue("package_name") to it.getValue("firebase_project_id")
        }
        val registrationsByPackage = mutableMapOf<String, MutableList<String>>()
        val registrationsByAppId = mutableMapOf<String, MutableList<String>>()
        val packageCountsByProject = mutableMapOf<String, Int>()
        val clientsByProject = mutableMapOf<String, List<*>>()
        expectedProjectIds.sorted().forEach { projectId ->
            val configFile = project.file("firebase-configs/$projectId/google-services.json")
            val config = readJsonObject(configFile) ?: return@forEach
            val projectInfo = config["project_info"] as? Map<*, *>
            val actualProjectId = value(projectInfo, "project_id")
            val projectNumber = value(projectInfo, "project_number")
            if (actualProjectId != projectId) {
                failures += "${configFile.relativeTo(project.projectDir)} has project_id '$actualProjectId'; expected '$projectId'"
            }
            if (projectNumbers[projectId] != projectNumber) {
                failures += "${configFile.relativeTo(project.projectDir)} has project_number '$projectNumber'; expected '${projectNumbers[projectId]}'"
            }
            val clients = config["client"] as? List<*>
            if (clients.isNullOrEmpty()) {
                failures += "${configFile.relativeTo(project.projectDir)} has no client array or no Android clients"
                return@forEach
            }
            clientsByProject[projectId] = clients
            val localPackages = mutableListOf<String>()
            clients.forEachIndexed { index, client ->
                val clientInfo = (client as? Map<*, *>)?.get("client_info") as? Map<*, *>
                val androidInfo = clientInfo?.get("android_client_info") as? Map<*, *>
                val packageName = value(androidInfo, "package_name")
                if (packageName.isBlank()) {
                    failures += "$projectId client ${index + 1} has no android_client_info.package_name"
                    return@forEachIndexed
                }
                localPackages += packageName
                registrationsByPackage.getOrPut(packageName) { mutableListOf() } += projectId

                val appId = value(clientInfo, "mobilesdk_app_id")
                val appIdPattern = Regex("^1:${Regex.escape(projectNumber)}:android:[0-9a-fA-F]+$")
                if (!appIdPattern.matches(appId)) {
                    failures += "$projectId client for $packageName has an invalid mobilesdk_app_id"
                } else {
                    registrationsByAppId.getOrPut(appId) { mutableListOf() } += "$projectId:$packageName"
                }

                val apiKeys = (client as? Map<*, *>)?.get("api_key") as? List<*>
                if (apiKeys.isNullOrEmpty() || apiKeys.none {
                        !value(it as? Map<*, *>, "current_key").isBlank()
                    }
                ) {
                    failures += "$projectId client for $packageName has no API-key configuration"
                }
            }
            localPackages.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
                .forEach { failures += "Duplicate package registration in $projectId: $it" }
            packageCountsByProject[projectId] = localPackages.size
        }

        officialByPackage.forEach { (packageName, expectedProjectId) ->
            val registeredProjects = registrationsByPackage[packageName].orEmpty()
            if (registeredProjects.size != 1) {
                failures += "$packageName must have exactly one Firebase registration; found ${registeredProjects.size}"
            }
            if (registeredProjects.any { it != expectedProjectId }) {
                failures += "$packageName is registered outside its assigned project $expectedProjectId"
            }
        }
        registrationsByPackage.forEach { (packageName, registeredProjects) ->
            if (packageName in retainedPackages) {
                if (registeredProjects != listOf("android-apps-004")) {
                    failures += "Retained deleted-app registration $packageName must remain only in android-apps-004"
                }
            } else if (packageName !in officialByPackage) {
                failures += "Unexpected non-official Firebase package registration: $packageName"
            }
        }
        retainedPackages.forEach { packageName ->
            if (registrationsByPackage[packageName] != listOf("android-apps-004")) {
                failures += "Expected retained deleted-app registration is missing from android-apps-004: $packageName"
            }
        }
        registrationsByAppId.filterValues { it.size > 1 }.keys.forEach {
            failures += "Duplicate mobilesdk_app_id across Firebase configurations: $it"
        }

        println("Official apps verified: ${registryById.size} (expected $expectedAppCount)")
        expectedProjectIds.sorted().forEach { projectId ->
            val officialCount = registryById.values.count { it.getValue("firebase_project_id") == projectId }
            println("$projectId: $officialCount official apps; ${packageCountsByProject[projectId] ?: 0} Android clients")
        }
        val nestedFirebaseConfigDirectory = rootProject.file("app").resolve("app").resolve("firebase-configs")
        if (nestedFirebaseConfigDirectory.exists()) {
            failures += "Unexpected nested app Firebase configuration directory exists"
        }
        if (explicitGoogleServicesPath.isNullOrBlank()) {
            val expectedSelectedConfig = project.file(
                "firebase-configs/${selectedTenant.firebaseProjectId}/google-services.json"
            )
            if (selectedFirebaseConfig.canonicalFile != expectedSelectedConfig.canonicalFile) {
                failures += "Selected tenant ${selectedTenant.id} does not resolve to its assigned Firebase project path"
            }
        }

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
        if (projectId != selectedTenant.firebaseProjectId) {
            throw GradleException(
                "FATAL: Firebase project ID mismatch in ${configFile.name}: " +
                    "expected '${selectedTenant.firebaseProjectId}', found '$projectId'"
            )
        }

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
            if (strictFirebaseValidation) {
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
            if (webClientIds.isEmpty() || androidCertHashes.isEmpty()) {
                val warningMsg = "WARNING: Google Sign-In OAuth clients incomplete for '${selectedTenant.packageName}' in $projectId (webClients=${webClientIds.size}, androidCerts=${androidCertHashes.size})."
                println(warningMsg)
                if (strictFirebaseValidation) {
                    throw GradleException("FATAL (Strict): $warningMsg")
                }
            }
        }
        if (failures.isNotEmpty()) {
            println("Firebase configuration verification found ${failures.size} issue(s):")
            failures.forEach { println("ERROR: $it") }
            throw GradleException("Firebase configuration verification failed")
        }
        println("Status:         VERIFIED SUCCESSFUL")
        println("==================================================")
    }
}

// ============================================================================
// Central AdMob Configuration (264 Apps, Single Publisher Account)
// ============================================================================
data class ResolvedAdMobConfig(
    val registrationStatus: String,
    val adsStatus: String,
    val publisherId: String,
    val appId: String,
    val bannerUnitId: String,
    val interstitialUnitId: String,
    val rewardedUnitId: String,
    val nativeUnitId: String,
    val appOpenUnitId: String,
    val adsConfigured: Boolean,
    val testDeviceIds: String,
    val issues: List<String>
)

val admobDemoPublisherDigits = "3940256099942544"
val admobDemoAppId = "ca-app-pub-$admobDemoPublisherDigits~3347511713"
val admobDemoBannerUnitId = "ca-app-pub-$admobDemoPublisherDigits/6300978111"
val admobDemoInterstitialUnitId = "ca-app-pub-$admobDemoPublisherDigits/1033173712"
val admobDemoRewardedUnitId = "ca-app-pub-$admobDemoPublisherDigits/5224354917"
val admobDemoNativeUnitId = "ca-app-pub-$admobDemoPublisherDigits/2247696110"
val admobDemoAppOpenUnitId = "ca-app-pub-$admobDemoPublisherDigits/9257395921"

val admobPublisherRegex = Regex("^pub-(\\d{16})$")
val admobAppIdRegex = Regex("^ca-app-pub-(\\d{16})~(\\d{10})$")
val admobUnitIdRegex = Regex("^ca-app-pub-(\\d{16})/(\\d{10})$")
val admobPlaceholderMarkers = listOf("test", "demo", "example", "placeholder", "xxxx", "sample", "fake")

fun isValidProductionAdMobId(value: String, isAppId: Boolean, expectedPublisherDigits: String?): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return "blank"
    val lower = trimmed.lowercase()
    if (admobPlaceholderMarkers.any { lower.contains(it) }) return "contains placeholder marker"
    val match = (if (isAppId) admobAppIdRegex else admobUnitIdRegex).matchEntire(trimmed)
        ?: return "invalid format"
    val pubDigits = match.groupValues[1]
    val suffix = match.groupValues[2]
    if (pubDigits == admobDemoPublisherDigits) return "uses forbidden Google demo publisher ID"
    if (pubDigits.all { it == '0' } || suffix.all { it == '0' } || suffix == "1234567890") {
        return "uses dummy/zero sequence"
    }
    if (!expectedPublisherDigits.isNullOrBlank() && pubDigits != expectedPublisherDigits) {
        return "publisher $pubDigits does not match central publisher $expectedPublisherDigits"
    }
    return null
}

@Suppress("UNCHECKED_CAST")
fun resolveTenantAdMobConfig(tenant: TenantBuildIdentity): ResolvedAdMobConfig {
    val registryFile = file("admob-configs/admob_registry.json")
    val envTestDevices = providers.gradleProperty("ADMOB_TEST_DEVICE_IDS")
        .orElse(providers.environmentVariable("ADMOB_TEST_DEVICE_IDS"))
        .orNull
        .orEmpty()
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    if (!registryFile.isFile) {
        return ResolvedAdMobConfig(
            registrationStatus = "PARTIAL",
            adsStatus = "ADS_DISABLED",
            publisherId = "",
            appId = "",
            bannerUnitId = "",
            interstitialUnitId = "",
            rewardedUnitId = "",
            nativeUnitId = "",
            appOpenUnitId = "",
            adsConfigured = false,
            testDeviceIds = envTestDevices.joinToString(","),
            issues = listOf("Registry file missing: ${registryFile.path}")
        )
    }

    val parsed = try {
        groovy.json.JsonSlurper().parse(registryFile) as? Map<String, Any?>
    } catch (e: Exception) {
        return ResolvedAdMobConfig(
            registrationStatus = "PARTIAL",
            adsStatus = "ADS_DISABLED",
            publisherId = "",
            appId = "",
            bannerUnitId = "",
            interstitialUnitId = "",
            rewardedUnitId = "",
            nativeUnitId = "",
            appOpenUnitId = "",
            adsConfigured = false,
            testDeviceIds = envTestDevices.joinToString(","),
            issues = listOf("Failed to parse admob_registry.json: ${e.message}")
        )
    } ?: emptyMap()

    val publisherId = (parsed["publisherId"] as? String)?.trim().orEmpty()
    val registryTestDevices = (parsed["testDeviceIds"] as? List<*>)
        .orEmpty()
        .mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
    val allTestDevices = (registryTestDevices + envTestDevices).distinct().joinToString(",")

    val apps = (parsed["apps"] as? List<Map<String, Any?>>).orEmpty()
    val entry = apps.firstOrNull { (it["id"] as? String)?.trim() == tenant.id }
        ?: apps.firstOrNull { (it["package"] as? String)?.trim() == tenant.packageName }

    if (entry == null) {
        return ResolvedAdMobConfig(
            registrationStatus = "PARTIAL",
            adsStatus = "ADS_DISABLED",
            publisherId = publisherId,
            appId = "",
            bannerUnitId = "",
            interstitialUnitId = "",
            rewardedUnitId = "",
            nativeUnitId = "",
            appOpenUnitId = "",
            adsConfigured = false,
            testDeviceIds = allTestDevices,
            issues = listOf("Tenant '${tenant.id}' (${tenant.packageName}) not found in admob_registry.json")
        )
    }

    val issues = mutableListOf<String>()
    val entryPackage = (entry["package"] as? String)?.trim().orEmpty()
    if (entryPackage.isNotEmpty() && entryPackage != tenant.packageName) {
        issues += "Package mismatch in admob_registry.json: expected '${tenant.packageName}', found '$entryPackage'"
    }

    val adsEnabledFlag = (entry["adsEnabled"] as? Boolean) ?: false
    val rawAppId = (entry["admobAppId"] as? String)?.trim().orEmpty()
    val rawBanner = (entry["bannerUnitId"] as? String)?.trim().orEmpty()
    val rawInterstitial = (entry["interstitialUnitId"] as? String)?.trim().orEmpty()
    val rawRewarded = (entry["rewardedUnitId"] as? String)?.trim().orEmpty()
    val rawNative = (entry["nativeUnitId"] as? String)?.trim().orEmpty()
    val rawAppOpen = (entry["appOpenUnitId"] as? String)?.trim().orEmpty()

    val expectedPubDigits = if (publisherId.isNotEmpty()) {
        val m = admobPublisherRegex.matchEntire(publisherId)
        if (m == null) {
            issues += "Invalid central publisherId format: '$publisherId'"
            null
        } else if (m.groupValues[1] == admobDemoPublisherDigits) {
            issues += "Central publisherId cannot be Google demo ID"
            null
        } else {
            m.groupValues[1]
        }
    } else {
        issues += "Central publisherId is blank"
        null
    }

    // Check uniqueness across all 264 apps
    val appIdOwners = mutableMapOf<String, MutableList<String>>()
    val unitIdOwners = mutableMapOf<String, MutableList<String>>()
    apps.forEach { a ->
        val aid = (a["id"] as? String)?.trim().orEmpty()
        val appAdId = (a["admobAppId"] as? String)?.trim().orEmpty()
        if (appAdId.isNotEmpty()) appIdOwners.getOrPut(appAdId) { mutableListOf() }.add(aid)
        listOf("bannerUnitId", "interstitialUnitId", "rewardedUnitId", "nativeUnitId", "appOpenUnitId").forEach { key ->
            val u = (a[key] as? String)?.trim().orEmpty()
            if (u.isNotEmpty()) unitIdOwners.getOrPut(u) { mutableListOf() }.add("$aid:$key")
        }
    }

    val appIdErr = isValidProductionAdMobId(rawAppId, isAppId = true, expectedPublisherDigits = expectedPubDigits)
    if (appIdErr != null) {
        issues += "admobAppId is invalid ($appIdErr)"
    } else if ((appIdOwners[rawAppId]?.size ?: 0) > 1) {
        issues += "admobAppId is duplicated across apps: ${appIdOwners[rawAppId]}"
    }

    val validAppPubDigits = admobAppIdRegex.matchEntire(rawAppId)?.groupValues?.get(1) ?: expectedPubDigits
    fun validateUnitOrBlank(fieldName: String, value: String): String {
        if (value.isEmpty()) return ""
        val err = isValidProductionAdMobId(value, isAppId = false, expectedPublisherDigits = validAppPubDigits)
        if (err != null) {
            issues += "$fieldName is invalid ($err)"
            return ""
        }
        if ((unitIdOwners[value]?.size ?: 0) > 1) {
            issues += "$fieldName is duplicated across apps/formats: ${unitIdOwners[value]}"
            return ""
        }
        return value
    }

    val validBanner = validateUnitOrBlank("bannerUnitId", rawBanner)
    fun validateRequiredUnit(fieldName: String, value: String): String {
        if (value.isBlank()) {
            issues += "$fieldName is blank"
            return ""
        }
        return validateUnitOrBlank(fieldName, value)
    }

    val validInterstitial = validateRequiredUnit("interstitialUnitId", rawInterstitial)
    val validRewarded = validateRequiredUnit("rewardedUnitId", rawRewarded)
    val validNative = validateUnitOrBlank("nativeUnitId", rawNative)
    val validAppOpen = validateUnitOrBlank("appOpenUnitId", rawAppOpen)

    val registrationStatus = if (
        appIdErr == null &&
        validInterstitial.isNotBlank() &&
        validRewarded.isNotBlank() &&
        (appIdOwners[rawAppId]?.size ?: 0) == 1 &&
        issues.none {
            it.startsWith("Package mismatch") ||
                it.startsWith("Invalid central") ||
                it.startsWith("Central publisherId")
        }
    ) {
        "CONFIGURED"
    } else {
        "PARTIAL"
    }
    val adsConfigured = adsEnabledFlag &&
        registrationStatus == "CONFIGURED" &&
        issues.none {
            it.startsWith("Package mismatch") ||
                it.startsWith("Invalid central") ||
                it.startsWith("Central publisherId")
        }

    return ResolvedAdMobConfig(
        registrationStatus = registrationStatus,
        adsStatus = if (adsEnabledFlag) "ADS_ENABLED" else "ADS_DISABLED",
        publisherId = publisherId,
        appId = if (appIdErr == null) rawAppId else "",
        bannerUnitId = validBanner,
        interstitialUnitId = validInterstitial,
        rewardedUnitId = validRewarded,
        nativeUnitId = validNative,
        appOpenUnitId = validAppOpen,
        adsConfigured = adsConfigured,
        testDeviceIds = allTestDevices,
        issues = issues
    )
}

val selectedAdMobConfig = resolveTenantAdMobConfig(selectedTenant)

fun generateAdMobManifestOverlay(buildType: String, appId: String): File {
    val overlayFile = project.file("build/generated/admob-manifest/$buildType/AndroidManifest.xml")
    overlayFile.parentFile.mkdirs()
    val metaBlock = if (appId.isNotBlank()) {
        """
        <meta-data
            android:name="com.google.android.gms.ads.APPLICATION_ID"
            android:value="$appId" />"""
    } else {
        "        <!-- AdMob ads disabled or required IDs unavailable: APPLICATION_ID omitted for Release safety -->"
    }
    val content = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application>
$metaBlock
    </application>
</manifest>
"""
    if (!overlayFile.isFile || overlayFile.readText() != content) {
        overlayFile.writeText(content)
    }
    return overlayFile
}

val debugAdMobManifestOverlay = generateAdMobManifestOverlay("debug", admobDemoAppId)
val releaseAdMobManifestOverlay = generateAdMobManifestOverlay(
    "release",
    if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.appId else ""
)

tasks.register("verifyAdMobConfiguration") {
    group = "verification"
    description = "Validates per-app Google AdMob configuration for the selected tenant app."
    doLast {
        println("==================================================")
        println("  ADMOB CONFIGURATION VERIFICATION")
        println("==================================================")
        println("App ID:          ${selectedTenant.id}")
        println("Package Name:    ${selectedTenant.packageName}")
        println("Publisher ID:    ${selectedAdMobConfig.publisherId.ifBlank { "(not configured yet)" }}")
        println("Registration:    ${selectedAdMobConfig.registrationStatus}")
        println("Ads Status:      ${selectedAdMobConfig.adsStatus}")
        println("Registered App:  ${selectedAdMobConfig.appId.ifBlank { "(missing or invalid)" }}")
        println("Release App ID:  ${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.appId else "(none — ads safely disabled)"}")
        println("Banner Unit:     ${selectedAdMobConfig.bannerUnitId.ifBlank { "(disabled)" }}")
        println("Interstitial:    ${selectedAdMobConfig.interstitialUnitId.ifBlank { "(disabled)" }}")
        println("Rewarded Unit:   ${selectedAdMobConfig.rewardedUnitId.ifBlank { "(disabled)" }}")
        println("Native Unit:     ${selectedAdMobConfig.nativeUnitId.ifBlank { "(disabled)" }}")
        println("App Open Unit:   ${selectedAdMobConfig.appOpenUnitId.ifBlank { "(disabled)" }}")
        if (selectedAdMobConfig.issues.isNotEmpty()) {
            println("Issues:")
            selectedAdMobConfig.issues.forEach { println(" - $it") }
        }
        val strict = providers.gradleProperty("strictAdMobValidation").orNull == "true"
        if (strict && selectedAdMobConfig.registrationStatus != "CONFIGURED") {
            throw GradleException(
                "FATAL (Strict AdMob): ${selectedTenant.id} is ${selectedAdMobConfig.registrationStatus}. " +
                    selectedAdMobConfig.issues.joinToString("; ")
            )
        }
        println("Debug Mode:      ALWAYS uses official Google demo IDs (never live ads)")
        println("==================================================")
    }
}


val versionRegistryFile = rootProject.file("app-versions.json")
val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.isFile) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val propMajor = versionProps.getProperty("VERSION_MAJOR")?.trim()?.toIntOrNull() ?: 1
val propMinor = versionProps.getProperty("VERSION_MINOR")?.trim()?.toIntOrNull() ?: 0
val propPatch = versionProps.getProperty("VERSION_PATCH")?.trim()?.toIntOrNull() ?: 0
val propQualifier = versionProps.getProperty("VERSION_QUALIFIER")?.trim().orEmpty()
val fallbackVersionName = buildString {
    append("$propMajor.$propMinor")
    if (propPatch > 0) append(".$propPatch")
    if (propQualifier.isNotEmpty()) append("-$propQualifier")
}

data class ResolvedAppVersion(
    val appId: String,
    val packageName: String,
    val versionCode: Int,
    val versionName: String,
    val appSlot: Int,
    val lastUploadedVersionCode: Int,
    val usedVersionCodes: Set<Int>,
    val registeredInRegistry: Boolean,
    val issues: List<String>
)

@Suppress("UNCHECKED_CAST")
fun loadVersionRegistryMap(): Pair<Int, Map<String, Map<String, Any?>>> {
    if (!versionRegistryFile.isFile) return 10_000 to emptyMap()
    val parsed = groovy.json.JsonSlurper().parse(versionRegistryFile) as? Map<String, Any?>
        ?: throw GradleException("FATAL: Invalid JSON object in ${versionRegistryFile.absolutePath}")
    val blockSize = (parsed["blockSize"] as? Number)?.toInt() ?: 10_000
    val apps = (parsed["apps"] as? Map<String, Map<String, Any?>>).orEmpty()
    return blockSize to apps
}

fun resolveSelectedTenantVersion(tenant: TenantBuildIdentity): ResolvedAppVersion {
    val issues = mutableListOf<String>()
    val maxPlayVersionCode = 2_100_000_000
    val rawVersionCodeProp = providers.gradleProperty("versionCode").orNull?.trim()
    val rawVersionNameProp = providers.gradleProperty("versionName").orNull?.trim()?.takeIf { it.isNotEmpty() }

    val (_, appsMap) = try {
        loadVersionRegistryMap()
    } catch (e: Exception) {
        issues += (e.message ?: "Failed to parse app-versions.json")
        return ResolvedAppVersion(
            appId = tenant.id,
            packageName = tenant.packageName,
            versionCode = rawVersionCodeProp?.toIntOrNull() ?: 1,
            versionName = rawVersionNameProp ?: fallbackVersionName,
            appSlot = -1,
            lastUploadedVersionCode = 0,
            usedVersionCodes = emptySet(),
            registeredInRegistry = false,
            issues = issues
        )
    }

    val entry = appsMap[tenant.id]
    if (entry == null) {
        issues += "Tenant '${tenant.id}' is not registered in app-versions.json"
        return ResolvedAppVersion(
            appId = tenant.id,
            packageName = tenant.packageName,
            versionCode = rawVersionCodeProp?.toIntOrNull() ?: 1,
            versionName = rawVersionNameProp ?: fallbackVersionName,
            appSlot = -1,
            lastUploadedVersionCode = 0,
            usedVersionCodes = emptySet(),
            registeredInRegistry = false,
            issues = issues
        )
    }

    val registryPkg = (entry["package"] as? String)?.trim().orEmpty()
    if (registryPkg != tenant.packageName) {
        issues += "Package mismatch in app-versions.json for '${tenant.id}': expected '${tenant.packageName}', found '$registryPkg'"
    }

    val appSlot = (entry["appSlot"] as? Number)?.toInt() ?: -1
    val registryVersionCode = (entry["versionCode"] as? Number)?.toInt() ?: -1
    val registryVersionName = (entry["versionName"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackVersionName
    val lastUploaded = (entry["lastUploadedVersionCode"] as? Number)?.toInt() ?: 0
    val usedCodes = (entry["usedVersionCodes"] as? List<*>)
        .orEmpty()
        .mapNotNull { (it as? Number)?.toInt() }
        .toSet()

    val effectiveVersionCode = if (!rawVersionCodeProp.isNullOrEmpty()) {
        rawVersionCodeProp.toIntOrNull() ?: run {
            issues += "Invalid -PversionCode override '$rawVersionCodeProp' (must be an integer)"
            registryVersionCode
        }
    } else {
        registryVersionCode
    }

    if (effectiveVersionCode < 1 || effectiveVersionCode > maxPlayVersionCode) {
        issues += "versionCode $effectiveVersionCode for '${tenant.id}' is outside valid Android range 1..$maxPlayVersionCode"
    }
    if (effectiveVersionCode <= lastUploaded) {
        issues += "versionCode $effectiveVersionCode for '${tenant.id}' must be strictly greater than lastUploadedVersionCode $lastUploaded"
    }
    if (effectiveVersionCode in usedCodes) {
        issues += "versionCode $effectiveVersionCode for '${tenant.id}' reuses an already-used versionCode"
    }

    val effectiveVersionName = rawVersionNameProp ?: registryVersionName
    if (!Regex("^[0-9]+\\.[0-9]+(\\.[0-9]+)?(-[A-Za-z0-9._-]+)?$").matches(effectiveVersionName)) {
        issues += "Invalid versionName '$effectiveVersionName' for '${tenant.id}'"
    }

    return ResolvedAppVersion(
        appId = tenant.id,
        packageName = tenant.packageName,
        versionCode = effectiveVersionCode,
        versionName = effectiveVersionName,
        appSlot = appSlot,
        lastUploadedVersionCode = lastUploaded,
        usedVersionCodes = usedCodes,
        registeredInRegistry = true,
        issues = issues
    )
}

val selectedAppVersion = resolveSelectedTenantVersion(selectedTenant)
val resolvedVersionCode = selectedAppVersion.versionCode
val resolvedVersionName = selectedAppVersion.versionName

tasks.register("printSelectedAppVersion") {
    group = "verification"
    description = "Prints resolved independent versionCode and versionName for the selected app."
    doLast {
        println("App ID:                  ${selectedAppVersion.appId}")
        println("Package Name:            ${selectedAppVersion.packageName}")
        println("App Slot:                ${selectedAppVersion.appSlot}")
        println("Version Code:            ${selectedAppVersion.versionCode}")
        println("Last Uploaded Floor:     ${selectedAppVersion.lastUploadedVersionCode}")
        println("Proposed Next Code:      ${selectedAppVersion.versionCode + 1}")
        println("Version Name:            ${selectedAppVersion.versionName}")
        println("Registered In Registry:  ${selectedAppVersion.registeredInRegistry}")
        if (selectedAppVersion.issues.isNotEmpty()) {
            println("Issues:")
            selectedAppVersion.issues.forEach { println(" - $it") }
        }
    }
}

val verifyAppVersionConfiguration = tasks.register("verifyAppVersionConfiguration") {
    group = "verification"
    description = "Validates independent per-app versionCode configuration for all 264 registered apps."
    doLast {
        val failures = mutableListOf<String>()
        if (!versionRegistryFile.isFile) {
            throw GradleException("FATAL: Missing per-app version registry: ${versionRegistryFile.absolutePath}")
        }
        val (blockSize, appsMap) = loadVersionRegistryMap()
        val expectedAppCount = 264
        val maxPlayVersionCode = 2_100_000_000
        val semverRegex = Regex("^[0-9]+\\.[0-9]+(\\.[0-9]+)?(-[A-Za-z0-9._-]+)?$")

        if (appsMap.size != expectedAppCount) {
            failures += "Expected exactly $expectedAppCount apps in app-versions.json; found ${appsMap.size}"
        }

        val catalogFile = project.file("src/main/assets/apps_config.json")
        @Suppress("UNCHECKED_CAST")
        val catalogEntries = (groovy.json.JsonSlurper().parse(catalogFile) as? List<Map<String, Any?>>).orEmpty()
        val catalogById = catalogEntries.associateBy { (it["id"] as? String)?.trim().orEmpty() }

        val seenPackages = mutableMapOf<String, MutableList<String>>()
        val seenSlots = mutableMapOf<Int, MutableList<String>>()
        val seenCodes = mutableMapOf<Int, MutableList<String>>()

        catalogById.forEach { (appId, cat) ->
            val entry = appsMap[appId]
            if (entry == null) {
                failures += "Missing app-versions.json entry for '$appId'"
                return@forEach
            }
            val expectedPkg = (cat["package"] as? String)?.trim().orEmpty()
            val pkg = (entry["package"] as? String)?.trim().orEmpty()
            if (pkg.isBlank() || pkg != expectedPkg) {
                failures += "$appId: package mismatch (expected '$expectedPkg', found '$pkg')"
            }
            seenPackages.getOrPut(pkg) { mutableListOf() }.add(appId)

            val slot = (entry["appSlot"] as? Number)?.toInt() ?: -1
            if (slot <= 0) {
                failures += "$appId: invalid appSlot $slot"
            } else {
                seenSlots.getOrPut(slot) { mutableListOf() }.add(appId)
            }

            val vc = (entry["versionCode"] as? Number)?.toInt() ?: -1
            val lastUploaded = (entry["lastUploadedVersionCode"] as? Number)?.toInt() ?: -1
            val used = (entry["usedVersionCodes"] as? List<*>)
                .orEmpty()
                .mapNotNull { (it as? Number)?.toInt() }
                .toSet()
            val vname = (entry["versionName"] as? String)?.trim().orEmpty()

            if (vc < 1 || vc > maxPlayVersionCode) {
                failures += "$appId: invalid versionCode $vc"
            } else {
                seenCodes.getOrPut(vc) { mutableListOf() }.add(appId)
                if (slot > 0) {
                    val blockMin = slot * blockSize + 1
                    val blockMax = (slot + 1) * blockSize - 1
                    if (vc < blockMin || vc > blockMax) {
                        failures += "$appId: versionCode $vc outside dedicated block [$blockMin, $blockMax]"
                    }
                }
            }
            if (lastUploaded < 0 || vc <= lastUploaded) {
                failures += "$appId: versionCode $vc must be > lastUploadedVersionCode $lastUploaded"
            }
            if (vc in used) {
                failures += "$appId: versionCode $vc reuses a previously used versionCode"
            }
            if (!semverRegex.matches(vname)) {
                failures += "$appId: invalid versionName '$vname'"
            }
        }

        seenPackages.filterValues { it.size > 1 }.forEach { (k, v) -> failures += "Duplicate package '$k': $v" }
        seenSlots.filterValues { it.size > 1 }.forEach { (k, v) -> failures += "Duplicate appSlot $k: $v" }
        seenCodes.filterValues { it.size > 1 }.forEach { (k, v) -> failures += "Duplicate versionCode $k: $v" }

        failures.addAll(selectedAppVersion.issues)

        if (failures.isNotEmpty()) {
            println("App version verification found ${failures.size} issue(s):")
            failures.forEach { println("ERROR: $it") }
            throw GradleException("App version verification failed (${failures.size} issue(s)).")
        }
        println(
            "App version verification PASSED: ${appsMap.size} unique apps; " +
                "selected '${selectedAppVersion.appId}' -> versionCode=${selectedAppVersion.versionCode}, " +
                "versionName='${selectedAppVersion.versionName}' (lastUploaded=${selectedAppVersion.lastUploadedVersionCode})."
        )
    }
}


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

val resolvedReleaseKeystoreFile = rootProject.file(configuredKeystorePath)
val hasCustomReleaseKeystore = resolvedReleaseKeystoreFile.isFile &&
    !configuredStorePassword.isNullOrBlank() &&
    !configuredKeyPassword.isNullOrBlank()

val releaseKeystorePath = resolvedReleaseKeystoreFile.path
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

        val appCheckDebugToken = resolveConfigValue("FIREBASE_APPCHECK_DEBUG_TOKEN")
        val legacyGooglePlayBasePlanIdsJson =
            (project.findProperty("GOOGLE_PLAY_BASE_PLAN_IDS_JSON") as? String)
                ?: System.getenv("GOOGLE_PLAY_BASE_PLAN_IDS_JSON")
                ?: dotEnvProps.getProperty("GOOGLE_PLAY_BASE_PLAN_IDS_JSON")
                ?: ""
        if (legacyGooglePlayBasePlanIdsJson.isNotBlank()) {
            throw GradleException(
                "GOOGLE_PLAY_BASE_PLAN_IDS_JSON is no longer supported. " +
                    "Configure the selected app in config/google-play-billing.json or its " +
                    "app-scoped GOOGLE_PLAY_BILLING_CONFIG_JSON override."
            )
        }
        val googlePlayBillingConfigJson = selectedGooglePlayBillingConfig
            .trim()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")

        buildConfigField("String", "APP_ID", "\"$buildAppId\"")
        buildConfigField("String", "TENANT_ID", "\"$buildTenantId\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${selectedTenant.firebaseProjectId}\"")
        buildConfigField("String", "FIREBASE_AUTH_TENANT_ID", "\"${selectedTenant.firebaseAuthTenantId}\"")
        buildConfigField("int", "APP_VERSION_CODE", "$resolvedVersionCode")
        buildConfigField("String", "APP_VERSION_NAME", "\"$resolvedVersionName\"")
        buildConfigField("String", "FIREBASE_APPCHECK_DEBUG_TOKEN", "\"$appCheckDebugToken\"")
        buildConfigField("String", "GOOGLE_PLAY_BILLING_CONFIG_JSON", "\"$googlePlayBillingConfigJson\"")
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
            storeFile = resolvedReleaseKeystoreFile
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

            // Debug/Dev builds ALWAYS use official Google demo IDs and test devices
            buildConfigField("boolean", "ADMOB_USE_TEST_MODE", "true")
            buildConfigField("boolean", "ADMOB_ADS_CONFIGURED", "true")
            buildConfigField("String", "ADMOB_REGISTRATION_STATUS", "\"${selectedAdMobConfig.registrationStatus}\"")
            buildConfigField("String", "ADMOB_ADS_STATUS", "\"${selectedAdMobConfig.adsStatus}\"")
            buildConfigField("String", "ADMOB_PUBLISHER_ID", "\"pub-$admobDemoPublisherDigits\"")
            buildConfigField("String", "ADMOB_APP_ID", "\"$admobDemoAppId\"")
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"$admobDemoBannerUnitId\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"$admobDemoInterstitialUnitId\"")
            buildConfigField("String", "ADMOB_REWARDED_UNIT_ID", "\"$admobDemoRewardedUnitId\"")
            buildConfigField("String", "ADMOB_NATIVE_UNIT_ID", "\"$admobDemoNativeUnitId\"")
            buildConfigField("String", "ADMOB_APP_OPEN_UNIT_ID", "\"$admobDemoAppOpenUnitId\"")
            buildConfigField("String", "ADMOB_TEST_DEVICE_IDS", "\"${selectedAdMobConfig.testDeviceIds}\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")

            // Release builds use ONLY verified, unique, non-demo app-specific IDs (or "" when disabled)
            buildConfigField("boolean", "ADMOB_USE_TEST_MODE", "false")
            buildConfigField("boolean", "ADMOB_ADS_CONFIGURED", "${selectedAdMobConfig.adsConfigured}")
            buildConfigField("String", "ADMOB_REGISTRATION_STATUS", "\"${selectedAdMobConfig.registrationStatus}\"")
            buildConfigField("String", "ADMOB_ADS_STATUS", "\"${selectedAdMobConfig.adsStatus}\"")
            buildConfigField("String", "ADMOB_PUBLISHER_ID", "\"${selectedAdMobConfig.publisherId}\"")
            buildConfigField("String", "ADMOB_APP_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.appId else ""}\"")
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.bannerUnitId else ""}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.interstitialUnitId else ""}\"")
            buildConfigField("String", "ADMOB_REWARDED_UNIT_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.rewardedUnitId else ""}\"")
            buildConfigField("String", "ADMOB_NATIVE_UNIT_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.nativeUnitId else ""}\"")
            buildConfigField("String", "ADMOB_APP_OPEN_UNIT_ID", "\"${if (selectedAdMobConfig.adsConfigured) selectedAdMobConfig.appOpenUnitId else ""}\"")
            buildConfigField("String", "ADMOB_TEST_DEVICE_IDS", "\"${selectedAdMobConfig.testDeviceIds}\"")
        }
    }

    sourceSets {
        if (generateAdMobAdminRegistryAsset != null) {
            getByName("main").assets.srcDir(admobAdminAssetsDirectory)
            tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
                .configureEach {
                    dependsOn(generateAdMobAdminRegistryAsset)
                }
        }
        if (generatePrivacyPolicyAdminRegistryAsset != null) {
            getByName("main").assets.srcDir(privacyPolicyAdminAssetsDirectory)
            tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
                .configureEach {
                    dependsOn(generatePrivacyPolicyAdminRegistryAsset)
                }
        }
        getByName("debug") {
            manifest.srcFile(debugAdMobManifestOverlay)
            res.srcDir(selectedTenantIconResourceDirectory)
        }
        getByName("release") {
            manifest.srcFile(releaseAdMobManifestOverlay)
            res.srcDir(selectedTenantIconResourceDirectory)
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

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        ignoreWarnings = true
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
        val requiredIconPaths = mutableListOf(
            "mipmap-anydpi-v26/$buildAppIconName.xml",
            "mipmap-anydpi-v26/$buildAppRoundIconName.xml"
        )
        if (selectedTenantIconResourceDirectory == tenantIconResourceDirectory) {
            val legacyDensities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
            val foregroundDensities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
            legacyDensities.forEach { density ->
                requiredIconPaths += "mipmap-$density/$buildAppIconName.png"
                requiredIconPaths += "mipmap-$density/${buildAppRoundIconName}.png"
            }
            foregroundDensities.forEach { density ->
                requiredIconPaths += "mipmap-$density/ic_launcher_foreground.png"
            }
            requiredIconPaths += "values/ic_launcher_background.xml"
        }
        val missingIconPaths = requiredIconPaths.filterNot {
            selectedTenantIconResourceDirectory.resolve(it).isFile
        }
        if (missingIconPaths.isNotEmpty()) {
            throw GradleException(
                "Launcher icon resources missing for ${selectedTenant.id}: ${missingIconPaths.joinToString()}"
            )
        }
        logger.lifecycle("Tenant build readiness for ${selectedTenant.id}: launcher icon available.")
    }
}

val safeTenantName = selectedTenant.name.lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
val tenantOutputDirectory =
    "outputs/tenant-aab/${safeTenantName}__${selectedTenant.packageName}"
val expectedReleaseKeystore = resolvedReleaseKeystoreFile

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
    dependsOn(verifyAppVersionConfiguration, validateTenantReleaseSigning)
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
    // implementation(libs.accompanist.permissions) // Unused; commented out to speed up dexing & reduce APK size
    implementation(libs.androidx.datastore.preferences)



    // Room & WorkManager
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    // Play Billing
    implementation(libs.billing.ktx)

    // Retrofit, OkHttp, Moshi, Gson
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    // implementation(libs.retrofit.converter.gson) // Unused; Retrofit uses Moshi
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    implementation(libs.gson)
    // implementation("net.objecthunter:exp4j:0.4.8") // Unused; commented out to speed up dexing & reduce APK size

    // Google Mobile Ads & UMP
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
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
    // debugImplementation(libs.leakcanary.android) // Unused; commented out to avoid heavy debug dexing overhead
}
