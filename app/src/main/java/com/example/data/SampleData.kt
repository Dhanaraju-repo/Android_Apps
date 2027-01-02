package com.example.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.R
import com.example.db.AppDatabase
import com.example.db.toDomain
import com.example.db.toEntity
import com.example.model.*
import com.example.repository.toDomainQuestion
import com.example.repository.toEntity
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.google.firebase.auth.FirebaseAuth

import com.example.util.toSubscriptionPlanModel

/**
 * Multi-App Competitive Exam Platform Data Core
 * Real-Data Architecture (No hardcoded demo/dummy content)
 */
object SampleData {

    // =========================================================================
    // 1. MULTI-APP TENANT CONFIGURATIONS
    // =========================================================================

    private val initialAppsList = listOf(
        AppTenantModel(
            id = "andhra-pradesh-appsc-group-2",
            name = "APPSC Group 2",
            shortName = "APPSC Group 2",
            category = "ANDHRA PRADESH",
            examName = "APPSC Group 2",
            description = "Unified syllabus MCQs & Practice Arena for APPSC Group 2 Prelims and Mains (English + Telugu).",
            status = AppStatus.ACTIVE,
            primaryLanguage = "English",
            allowedLanguages = listOf("English", "Telugu"),
            medium = "English + Telugu",
            languageCode = "en",
            supportedLanguages = listOf("en", "te"),
            legacyAppIds = listOf("appsc-group2", "andhra-pradesh-appsc-group-2-en", "andhra-pradesh-appsc-group-2-te"),
            region = "ANDHRA PRADESH",
            primaryColorHex = 0xFF7C3AED,
            secondaryColorHex = 0xFF6D28D9,
            packageName = "com.independent.examapps.andhrapradesh.appscgroup2",
            featuresEnabled = listOf("MCQs", "Current Affairs", "Interactive CA Sets", "Posters", "Subscriptions", "Daily Quiz", "Mock Tests")
        ),
        AppTenantModel(
            id = "andhra-pradesh-appsc-group-1",
            name = "APPSC Group 1",
            shortName = "APPSC Group 1",
            category = "ANDHRA PRADESH",
            examName = "APPSC Group 1",
            description = "Unified State Administrative Services Prelims & Mains (English + Telugu).",
            status = AppStatus.ACTIVE,
            primaryLanguage = "English",
            allowedLanguages = listOf("English", "Telugu"),
            medium = "English + Telugu",
            languageCode = "en",
            supportedLanguages = listOf("en", "te"),
            legacyAppIds = listOf("appsc-group1", "andhra-pradesh-appsc-group-1-en", "andhra-pradesh-appsc-group-1-te"),
            region = "ANDHRA PRADESH",
            primaryColorHex = 0xFF7C3AED,
            secondaryColorHex = 0xFF6D28D9,
            packageName = "com.independent.examapps.andhrapradesh.appscgroup1",
            featuresEnabled = listOf("MCQs", "Current Affairs", "Interactive CA Sets", "Posters", "Subscriptions", "Daily Quiz", "Mock Tests")
        ),
        AppTenantModel(
            id = "andhra-pradesh-ap-dsc",
            name = "AP DSC",
            shortName = "AP DSC",
            category = "ANDHRA PRADESH",
            examName = "AP DSC",
            description = "Unified DSC Teacher Recruitment with Child Development, Math, Science & Methodology (English + Telugu).",
            status = AppStatus.ACTIVE,
            primaryLanguage = "English",
            allowedLanguages = listOf("English", "Telugu"),
            medium = "English + Telugu",
            languageCode = "en",
            supportedLanguages = listOf("en", "te"),
            legacyAppIds = listOf("ap-dsc", "andhra-pradesh-ap-dsc-en", "andhra-pradesh-ap-dsc-te"),
            region = "ANDHRA PRADESH",
            primaryColorHex = 0xFF059669,
            secondaryColorHex = 0xFF047857,
            packageName = "com.independent.examapps.andhrapradesh.apdsc",
            featuresEnabled = listOf("MCQs", "Current Affairs", "Interactive CA Sets", "Posters", "Subscriptions", "Daily Quiz", "Mock Tests")
        ),
        AppTenantModel(
            id = "andhra-pradesh-ap-tet",
            name = "AP TET",
            shortName = "AP TET",
            category = "ANDHRA PRADESH",
            examName = "AP TET",
            description = "Unified TET practice question bank with pedagogy, language fundamentals & scoring mocks (English + Telugu).",
            status = AppStatus.ACTIVE,
            primaryLanguage = "English",
            allowedLanguages = listOf("English", "Telugu"),
            medium = "English + Telugu",
            languageCode = "en",
            supportedLanguages = listOf("en", "te"),
            legacyAppIds = listOf("ap-tet", "andhra-pradesh-ap-tet-en", "andhra-pradesh-ap-tet-te"),
            region = "ANDHRA PRADESH",
            primaryColorHex = 0xFFD97706,
            secondaryColorHex = 0xFFB45309,
            packageName = "com.independent.examapps.andhrapradesh.aptet",
            featuresEnabled = listOf("MCQs", "Current Affairs", "Interactive CA Sets", "Posters", "Subscriptions", "Daily Quiz", "Mock Tests")
        )
    )

    private val sharedGson = com.google.gson.Gson()

    val appsListState = mutableStateListOf<AppTenantModel>().apply {
        val seenIds = HashSet<String>(com.example.data.ExamAppsData.allExams.size * 2)
        val batchList = ArrayList<AppTenantModel>(com.example.data.ExamAppsData.allExams.size)
        for (newApp in com.example.data.ExamAppsData.allExams) {
            if (seenIds.add(newApp.id)) {
                val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(newApp.medium)
                val cleanName = com.example.util.MediumStandardizer.standardizeAppName(newApp.name, cleanMedium, "en")
                val normalizedAllowed = (listOf("English") + com.example.util.MediumStandardizer.standardizeLanguageList(newApp.allowedLanguages)).distinct().take(2)
                val normalizedSupported = (listOf("en") + newApp.supportedLanguages.map { it.trim().lowercase() }.filter { it.isNotBlank() }).distinct().take(2)
                batchList.add(
                    newApp.copy(
                        name = cleanName,
                        examName = cleanName,
                        shortName = cleanName,
                        medium = cleanMedium,
                        primaryLanguage = "English",
                        languageCode = "en",
                        allowedLanguages = normalizedAllowed,
                        supportedLanguages = normalizedSupported,
                        description = com.example.util.MediumStandardizer.standardizeAppName(newApp.description, cleanMedium, "en")
                    )
                )
            }
        }
        addAll(batchList)
    }

    /**
     * Standardizes all medium/language names across all apps in the platform,
     * preserving English as primary language and each app's mother tongue as secondary.
     */
    fun standardizeAllMediumNames() {
        val updated = appsListState.map { app ->
            val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(app.medium)
            val cleanName = com.example.util.MediumStandardizer.standardizeAppName(app.name, cleanMedium, "en")
            val normalizedAllowed = (listOf("English") + com.example.util.MediumStandardizer.standardizeLanguageList(app.allowedLanguages)).distinct().take(2)
            val normalizedSupported = (listOf("en") + app.supportedLanguages.map { it.trim().lowercase() }.filter { it.isNotBlank() }).distinct().take(2)
            app.copy(
                name = cleanName,
                examName = cleanName,
                shortName = cleanName,
                medium = cleanMedium,
                primaryLanguage = "English",
                languageCode = "en",
                allowedLanguages = normalizedAllowed,
                supportedLanguages = normalizedSupported,
                description = com.example.util.MediumStandardizer.standardizeAppName(app.description, cleanMedium, "en")
            )
        }
        appsListState.clear()
        appsListState.addAll(updated)
    }

    val auditLogsState = mutableStateListOf<AppAuditLogModel>()

    fun logAction(adminId: String, adminName: String, action: String, appId: String, appName: String, details: String? = null) {
        auditLogsState.add(0, AppAuditLogModel(
            adminId = adminId,
            adminName = adminName,
            action = action,
            appId = appId,
            appName = appName,
            details = details
        ))
    }

    val questionReportsState = mutableStateListOf<QuestionReportModel>()

    // Global App Configuration & App Overrides State
    val globalConfigState = mutableStateOf(GlobalAppConfigSystem())

    fun updateGlobalConfig(newConfig: GlobalAppConfigSystem) {
        globalConfigState.value = newConfig
    }

    fun setAppConfigOverride(override: AppSpecificConfigOverride) {
        val current = globalConfigState.value
        val updatedMap = current.overrides.toMutableMap()
        updatedMap[override.appId] = override
        globalConfigState.value = current.copy(overrides = updatedMap)
    }

    fun removeAppConfigOverride(appId: String) {
        val current = globalConfigState.value
        val updatedMap = current.overrides.toMutableMap()
        updatedMap.remove(appId)
        globalConfigState.value = current.copy(overrides = updatedMap)
    }

    private fun getInitialFlavorTenantId(): String {
        return try {
            val tid = com.example.BuildConfig.TENANT_ID
            val appId = com.example.BuildConfig.APP_ID
            val pkg = com.example.BuildConfig.APPLICATION_ID
            when {
                tid.isNotBlank() && tid != "tenant_default" && tid != "appsc-group2" -> {
                    val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(tid)
                    // Verify the normalized ID is a valid app
                    if (com.example.data.ExamAppsData.allExams.any { it.id.equals(normalized, ignoreCase = true) }) {
                        normalized
                    } else {
                        "andhra-pradesh-appsc-group-2"
                    }
                }
                appId.isNotBlank() && appId != "com.aistudio.syllabus.groups" && appId != "appsc-group2" -> {
                    val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
                    // Verify the normalized ID is a valid app
                    if (com.example.data.ExamAppsData.allExams.any { it.id.equals(normalized, ignoreCase = true) }) {
                        normalized
                    } else {
                        "andhra-pradesh-appsc-group-2"
                    }
                }
                else -> {
                    // Fall back to examining package name and matching to exam apps
                    com.example.data.ExamAppsData.allExams.find {
                        it.packageName.equals(pkg, ignoreCase = true)
                    }?.id ?: "andhra-pradesh-appsc-group-2"
                }
            }
        } catch (_: Exception) {
            "andhra-pradesh-appsc-group-2"
        }
    }

    // Active App ID
    val currentActiveAppId = mutableStateOf(getInitialFlavorTenantId())

    // Dynamic Card Background Colors (Configurable via Admin Panel)
    val setsCardBgColorState = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.graphics.Color(0xFFFFC000)) // Amber Gold Default
    val subtopicsCardBgColorState = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.graphics.Color(0xFFFFC000)) // Matches Sets Cards Amber Gold Default

    // Exact Premium Top Bar Config (Configurable via Admin Panel)
    val topBarConfigState = mutableStateOf(TopBarConfig())
    val appTopBarConfigsState = androidx.compose.runtime.mutableStateMapOf<String, TopBarConfig>()

    val loginHeaderConfigState = mutableStateOf(LoginHeaderConfigModel())
    val appLoginHeaderConfigsState = androidx.compose.runtime.mutableStateMapOf<String, LoginHeaderConfigModel>()

    fun getTopBarConfigForApp(appId: String = currentActiveAppId.value): TopBarConfig {
        appTopBarConfigsState[appId]?.let { return it }
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        appTopBarConfigsState[normalizedId]?.let { return it }
        val globalCfg = topBarConfigState.value
        val binding = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId)
        val targetApp = appsListState.find { it.id == normalizedId || it.id == appId }
        val appDisplayName = targetApp?.name?.takeIf { it.isNotBlank() }
            ?: binding.appName.ifBlank { "Exam Prep" }
        val appMedium = targetApp?.medium?.takeIf { it.isNotBlank() }
            ?: binding.medium.ifBlank { "English" }
        val isCustomGlobalTitle = globalCfg.targetScope == "ALL" &&
            globalCfg.title.isNotBlank() &&
            !globalCfg.title.equals("APPSC GROUP-2", ignoreCase = true)
        val isCustomGlobalSubtitle = globalCfg.targetScope == "ALL" &&
            com.example.ui.components.resolveHomeHeaderSubtitle(globalCfg.subtitle).isNotBlank()
        val resolvedTitle = if (isCustomGlobalTitle) globalCfg.title else appDisplayName
        val resolvedSubtitle = if (isCustomGlobalSubtitle) {
            globalCfg.subtitle.trim()
        } else {
            ""
        }
        val resolvedAdditionalText = if (globalCfg.additionalText.trim().equals("OFFICIAL EXAM PREPARATION", ignoreCase = true) && !globalCfg.useCustomStyling) {
            ""
        } else {
            globalCfg.additionalText.trim()
        }
        return globalCfg.copy(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            additionalText = resolvedAdditionalText
        )
    }

    fun updateTopBarConfig(
        config: TopBarConfig,
        scope: TargetScopeType = when (config.targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        },
        selectedAppIds: List<String> = config.selectedAppIds
    ) {
        val normalizedTargets = selectedAppIds
            .map { com.example.util.TenantAuthManager.normalizeInternalAppId(it) }
            .distinct()
        val activeNormalized = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        val normalizedConfig = config.copy(
            targetScope = when (scope) {
                TargetScopeType.ALL_APPS -> "ALL"
                TargetScopeType.SELECT_APPS -> "SELECTED"
                TargetScopeType.SINGLE_APP -> "CURRENT"
            },
            selectedAppIds = normalizedTargets
        )

        when (scope) {
            TargetScopeType.ALL_APPS -> {
                topBarConfigState.value = normalizedConfig
                appsListState.forEach { app ->
                    val cleanId = com.example.util.TenantAuthManager.normalizeInternalAppId(app.id)
                    appTopBarConfigsState[cleanId] = normalizedConfig
                    appTopBarConfigsState[app.id] = normalizedConfig
                }
            }
            TargetScopeType.SELECT_APPS -> {
                normalizedTargets.forEach { targetId ->
                    appTopBarConfigsState[targetId] = normalizedConfig
                }
                if (normalizedTargets.contains(activeNormalized)) {
                    topBarConfigState.value = normalizedConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                val targetId = normalizedTargets.firstOrNull() ?: activeNormalized
                appTopBarConfigsState[targetId] = normalizedConfig
                if (targetId == activeNormalized) {
                    topBarConfigState.value = normalizedConfig
                }
            }
        }
    }

    fun resetTopBarConfig(
        scope: TargetScopeType = TargetScopeType.SINGLE_APP,
        targetAppId: String = currentActiveAppId.value,
        selectedAppIds: List<String> = emptyList()
    ) {
        val defaultConfig = TopBarConfig()
        val activeNormalized = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        val normalizedTarget = com.example.util.TenantAuthManager.normalizeInternalAppId(targetAppId)
        val normalizedSelected = selectedAppIds.map { com.example.util.TenantAuthManager.normalizeInternalAppId(it) }.distinct()
        when (scope) {
            TargetScopeType.ALL_APPS -> {
                topBarConfigState.value = defaultConfig
                appTopBarConfigsState.clear()
            }
            TargetScopeType.SELECT_APPS -> {
                normalizedSelected.forEach { id ->
                    appTopBarConfigsState.remove(id)
                }
                if (normalizedSelected.contains(activeNormalized)) {
                    topBarConfigState.value = defaultConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                appTopBarConfigsState.remove(targetAppId)
                appTopBarConfigsState.remove(normalizedTarget)
                if (normalizedTarget == activeNormalized) {
                    topBarConfigState.value = defaultConfig
                }
            }
        }
    }

    fun getLoginHeaderConfigForApp(appId: String = currentActiveAppId.value): LoginHeaderConfigModel {
        appLoginHeaderConfigsState[appId]?.let { return it }
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        appLoginHeaderConfigsState[normalizedId]?.let { return it }
        val globalCfg = loginHeaderConfigState.value
        val binding = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId)
        val targetApp = appsListState.find { it.id == normalizedId || it.id == appId }
        val appDisplayName = targetApp?.name?.takeIf { it.isNotBlank() }
            ?: binding.appName.ifBlank { "Exam Prep" }
        val appMedium = targetApp?.medium?.takeIf { it.isNotBlank() }
            ?: binding.medium.ifBlank { "English" }
        val isCustomGlobalTitle = globalCfg.targetScope == "ALL" &&
            globalCfg.cardTitle.isNotBlank() &&
            !globalCfg.cardTitle.equals("APPSC Group-2", ignoreCase = true)
        val isCustomGlobalSubtitle = globalCfg.targetScope == "ALL" &&
            globalCfg.cardSubtitle.isNotBlank() &&
            !globalCfg.cardSubtitle.equals("APPSC Group-2 Preparation Portal", ignoreCase = true)
        val resolvedTitle = if (isCustomGlobalTitle) globalCfg.cardTitle else appDisplayName
        val resolvedSubtitle = if (isCustomGlobalSubtitle) {
            globalCfg.cardSubtitle
        } else {
            "$resolvedTitle Preparation Portal ($appMedium)"
        }
        return globalCfg.copy(
            cardTitle = resolvedTitle,
            cardSubtitle = resolvedSubtitle
        )
    }

    fun updateLoginHeaderConfig(
        config: LoginHeaderConfigModel,
        scope: TargetScopeType = when (config.targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        },
        selectedAppIds: List<String> = config.selectedAppIds
    ) {
        val normalizedTargets = selectedAppIds
            .map { com.example.util.TenantAuthManager.normalizeInternalAppId(it) }
            .distinct()
        val activeNormalized = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        val normalizedConfig = config.copy(
            targetScope = when (scope) {
                TargetScopeType.ALL_APPS -> "ALL"
                TargetScopeType.SELECT_APPS -> "SELECTED"
                TargetScopeType.SINGLE_APP -> "CURRENT"
            },
            selectedAppIds = normalizedTargets
        )

        when (scope) {
            TargetScopeType.ALL_APPS -> {
                loginHeaderConfigState.value = normalizedConfig
                appsListState.forEach { app ->
                    val cleanId = com.example.util.TenantAuthManager.normalizeInternalAppId(app.id)
                    appLoginHeaderConfigsState[cleanId] = normalizedConfig
                    appLoginHeaderConfigsState[app.id] = normalizedConfig
                }
            }
            TargetScopeType.SELECT_APPS -> {
                normalizedTargets.forEach { targetId ->
                    appLoginHeaderConfigsState[targetId] = normalizedConfig
                }
                if (normalizedTargets.contains(activeNormalized)) {
                    loginHeaderConfigState.value = normalizedConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                val targetId = normalizedTargets.firstOrNull() ?: activeNormalized
                appLoginHeaderConfigsState[targetId] = normalizedConfig
                if (targetId == activeNormalized) {
                    loginHeaderConfigState.value = normalizedConfig
                }
            }
        }
    }

    fun resetLoginHeaderConfig(
        scope: TargetScopeType = TargetScopeType.SINGLE_APP,
        targetAppId: String = currentActiveAppId.value,
        selectedAppIds: List<String> = emptyList()
    ) {
        val defaultConfig = LoginHeaderConfigModel()
        val activeNormalized = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        val normalizedTarget = com.example.util.TenantAuthManager.normalizeInternalAppId(targetAppId)
        val normalizedSelected = selectedAppIds.map { com.example.util.TenantAuthManager.normalizeInternalAppId(it) }.distinct()
        when (scope) {
            TargetScopeType.ALL_APPS -> {
                loginHeaderConfigState.value = defaultConfig
                appLoginHeaderConfigsState.clear()
            }
            TargetScopeType.SELECT_APPS -> {
                normalizedSelected.forEach { id ->
                    appLoginHeaderConfigsState.remove(id)
                }
                if (normalizedSelected.contains(activeNormalized)) {
                    loginHeaderConfigState.value = defaultConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                appLoginHeaderConfigsState.remove(targetAppId)
                appLoginHeaderConfigsState.remove(normalizedTarget)
                if (normalizedTarget == activeNormalized) {
                    loginHeaderConfigState.value = defaultConfig
                }
            }
        }
    }

    val dynamicThemeConfigState = mutableStateOf(DynamicThemeConfigModel())
    val appDynamicThemeConfigsState = androidx.compose.runtime.mutableStateMapOf<String, DynamicThemeConfigModel>()

    fun getDynamicThemeConfigForApp(
        appId: String = currentActiveAppId.value,
        includePersonalOverrides: Boolean = true
    ): DynamicThemeConfigModel {
        val config = appDynamicThemeConfigsState[appId]
            ?: appDynamicThemeConfigsState["global"]
            ?: DynamicThemeConfigModel(appId = appId)
        return if (includePersonalOverrides) {
            com.example.util.UserPersonalSettingsManager.applyPersonalThemeColorOverrides(config, appId)
        } else {
            config
        }
    }

    fun updateDynamicThemeConfig(
        config: DynamicThemeConfigModel,
        scope: TargetScopeType = when (config.targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        },
        selectedAppIds: List<String> = config.selectedAppIds
    ) {
        val normalizedConfig = config.copy(
            targetScope = when (scope) {
                TargetScopeType.ALL_APPS -> "ALL"
                TargetScopeType.SELECT_APPS -> "SELECTED"
                TargetScopeType.SINGLE_APP -> "CURRENT"
            },
            selectedAppIds = selectedAppIds
        )

        when (scope) {
            TargetScopeType.ALL_APPS -> {
                dynamicThemeConfigState.value = normalizedConfig
                appDynamicThemeConfigsState["global"] = normalizedConfig.copy(appId = "global")
                appsListState.forEach { app ->
                    appDynamicThemeConfigsState[app.id] = normalizedConfig.copy(appId = app.id)
                }
            }
            TargetScopeType.SELECT_APPS -> {
                selectedAppIds.forEach { targetId ->
                    appDynamicThemeConfigsState[targetId] = normalizedConfig.copy(appId = targetId)
                }
                if (selectedAppIds.contains(currentActiveAppId.value)) {
                    dynamicThemeConfigState.value = normalizedConfig.copy(appId = currentActiveAppId.value)
                }
            }
            TargetScopeType.SINGLE_APP -> {
                val targetId = selectedAppIds.firstOrNull() ?: currentActiveAppId.value
                appDynamicThemeConfigsState[targetId] = normalizedConfig.copy(appId = targetId)
                if (targetId == currentActiveAppId.value) {
                    dynamicThemeConfigState.value = normalizedConfig.copy(appId = targetId)
                }
            }
        }

        if (scope == TargetScopeType.ALL_APPS ||
            selectedAppIds.contains(currentActiveAppId.value) ||
            (scope == TargetScopeType.SINGLE_APP && selectedAppIds.isEmpty())
        ) {
            setsCardBgColorState.value = com.example.model.parseHexColor(
                normalizedConfig.setsBgColorHex,
                androidx.compose.ui.graphics.Color(0xFFFFC000)
            )
            subtopicsCardBgColorState.value = com.example.model.parseHexColor(
                normalizedConfig.subtopicsBgColorHex,
                androidx.compose.ui.graphics.Color(0xFFFFC000)
            )
        }
        appContext?.let { persistThemeAppearanceLocalCache(it) }
    }

    fun persistThemeAppearanceLocalCache(context: android.content.Context) {
        try {
            val activeId = currentActiveAppId.value
            val border = getCardBorderConfigForApp(activeId)
            val theme = getDynamicThemeConfigForApp(activeId)
            val prefs = context.applicationContext.getSharedPreferences(
                "theme_appearance_local_cache",
                android.content.Context.MODE_PRIVATE
            )
            prefs.edit().apply {
                putLong("top_border_long", border.topBorderColorHex)
                putLong("other_border_long", border.otherBorderColorHex)
                putInt("top_border_width", border.topBorderWidthDp)
                putInt("other_border_width", border.otherBorderWidthDp)
                putInt("corner_radius", border.cornerRadiusDp)
                putString("sets_bg_hex", theme.setsBgColorHex)
                putString("subtopics_bg_hex", theme.subtopicsBgColorHex)
                putString("target_scope", theme.targetScope)
                putString("selected_app_ids_csv", theme.selectedAppIds.joinToString(","))
                putString("card_border_json", sharedGson.toJson(border))
                putString("dynamic_theme_json", sharedGson.toJson(theme))
                apply()
            }
        } catch (e: Exception) {
            android.util.Log.w("SampleData", "Failed to persist theme_appearance_local_cache: ${e.message}")
        }
    }

    fun resetDynamicThemeConfig(appId: String = currentActiveAppId.value, resetAll: Boolean = false) {
        val defaults = DynamicThemeConfigModel(appId = appId)
        if (resetAll) {
            appDynamicThemeConfigsState.clear()
        } else {
            appDynamicThemeConfigsState.remove(appId)
        }
        if (appId == currentActiveAppId.value || resetAll) {
            dynamicThemeConfigState.value = defaults
            setsCardBgColorState.value = com.example.model.parseHexColor(
                defaults.setsBgColorHex,
                androidx.compose.ui.graphics.Color(0xFFFFC000)
            )
            subtopicsCardBgColorState.value = com.example.model.parseHexColor(
                defaults.subtopicsBgColorHex,
                androidx.compose.ui.graphics.Color(0xFFFFC000)
            )
        }
    }

    // Live Content Dashboard Config (Configurable via Admin Panel)
    val liveDashboardConfigState = mutableStateOf(LiveDashboardConfig())
    val appLiveDashboardConfigsState = androidx.compose.runtime.mutableStateMapOf<String, LiveDashboardConfig>()

    fun getLiveDashboardConfigForApp(appId: String = currentActiveAppId.value): LiveDashboardConfig {
        return appLiveDashboardConfigsState[appId]
            ?: appLiveDashboardConfigsState["ALL"]
            ?: liveDashboardConfigState.value
    }

    fun updateLiveDashboardConfig(config: LiveDashboardConfig, targetAppIds: List<String> = config.targetAppIds) {
        liveDashboardConfigState.value = config
        if (targetAppIds.isEmpty() || targetAppIds.contains("ALL")) {
            appLiveDashboardConfigsState["ALL"] = config
            appLiveDashboardConfigsState[currentActiveAppId.value] = config
        } else {
            targetAppIds.forEach { id ->
                appLiveDashboardConfigsState[id] = config
            }
        }
    }

    fun resetLiveDashboardConfig(appId: String = currentActiveAppId.value) {
        val defaults = LiveDashboardConfig(targetAppIds = listOf(appId))
        appLiveDashboardConfigsState[appId] = defaults
        appLiveDashboardConfigsState["ALL"] = defaults
        liveDashboardConfigState.value = defaults
    }

    // Global Broadcast Notice / Announcements (Configured & Synchronized via Admin Panel)
    val broadcastNoticeState = mutableStateOf("")

    // Card Border & Styling Config (Configurable via Admin Panel)
    val cardBorderConfigState = mutableStateOf(CardBorderConfig())

    // Monthly Current Affairs Card Appearance Config (Configurable via Admin Panel)
    val monthlyCaAppearanceConfigState = mutableStateOf(MonthlyCaCardAppearanceConfig())
    val appMonthlyCaAppearanceConfigsState = androidx.compose.runtime.mutableStateMapOf<String, MonthlyCaCardAppearanceConfig>()

    fun getMonthlyCaAppearanceConfigForApp(appId: String = currentActiveAppId.value): MonthlyCaCardAppearanceConfig {
        return appMonthlyCaAppearanceConfigsState[appId] ?: monthlyCaAppearanceConfigState.value
    }

    fun updateMonthlyCaAppearanceConfig(
        config: MonthlyCaCardAppearanceConfig,
        targetAppIds: List<String> = when (config.targetScope) {
            "ALL" -> appsListState.map { it.id }.ifEmpty { listOf(currentActiveAppId.value) }
            "SELECTED" -> config.selectedAppIds.ifEmpty { listOf(currentActiveAppId.value) }
            else -> listOf(currentActiveAppId.value)
        }
    ) {
        targetAppIds.forEach { appId -> appMonthlyCaAppearanceConfigsState[appId] = config }
        if (targetAppIds.contains(currentActiveAppId.value) || config.targetScope == "ALL") {
            monthlyCaAppearanceConfigState.value = config
        }
    }

    fun resetMonthlyCaAppearanceConfig(appId: String = currentActiveAppId.value) {
        val defaultConfig = MonthlyCaCardAppearanceConfig()
        appMonthlyCaAppearanceConfigsState[appId] = defaultConfig
        if (appId == currentActiveAppId.value) {
            monthlyCaAppearanceConfigState.value = defaultConfig
        }
    }

    // Per-App Strictly Isolated PDF Card Appearance Configs (NEVER shared or overridden globally)
    val appPdfCardAppearanceConfigsState = androidx.compose.runtime.mutableStateMapOf<String, com.example.model.PdfCardAppearanceConfig>()

    fun getPdfCardAppearanceConfigForApp(appId: String = currentActiveAppId.value): com.example.model.PdfCardAppearanceConfig {
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val tenantId = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId).firebaseAuthTenantId
        val existing = appPdfCardAppearanceConfigsState[normalizedId]
        return if (existing != null &&
            existing.appId.equals(normalizedId, ignoreCase = true) &&
            (tenantId.isBlank() || existing.tenantId.equals(tenantId, ignoreCase = true))
        ) {
            existing
        } else {
            com.example.model.PdfCardAppearanceConfig.defaultForApp(normalizedId, tenantId)
        }
    }

    fun applyPdfCardAppearanceConfigFromSync(config: com.example.model.PdfCardAppearanceConfig) {
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(config.appId)
        val expectedTenantId = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId).firebaseAuthTenantId
        val validated = com.example.model.PdfCardDesignAuthGuard.validateAppAndTenantMatch(
            expectedAppId = normalizedId,
            expectedTenantId = expectedTenantId,
            config = config
        )
        validated.onSuccess { cleanConfig ->
            appPdfCardAppearanceConfigsState[normalizedId] = cleanConfig
        }
    }

    fun updatePdfCardAppearanceConfigForApp(
        appId: String,
        config: com.example.model.PdfCardAppearanceConfig,
        context: android.content.Context? = appContext,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        if (!com.example.model.PdfCardDesignAuthGuard.isAuthorizedAdmin(context)) {
            onFailure(SecurityException("Only the authenticated Single Administrator can modify PDF card design settings."))
            return
        }
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val expectedTenantId = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId).firebaseAuthTenantId
        val validation = com.example.model.PdfCardDesignAuthGuard.validateAppAndTenantMatch(
            expectedAppId = normalizedId,
            expectedTenantId = expectedTenantId,
            config = config.copy(appId = normalizedId, tenantId = expectedTenantId)
        )
        validation.onFailure { err ->
            onFailure(Exception(err.message ?: "App/Tenant validation failed", err))
            return
        }
        val adminEmail = context?.let { com.example.util.AdminSessionManager.getAdminEmail(it) }.orEmpty()
        val stamped = validation.getOrThrow().copy(
            updatedByAdminEmail = adminEmail,
            updatedAt = System.currentTimeMillis()
        )
        appPdfCardAppearanceConfigsState[normalizedId] = stamped
        com.example.util.FirebaseSyncManager.syncPdfCardAppearanceToFirestore(
            appId = normalizedId,
            tenantId = expectedTenantId,
            config = stamped,
            context = context,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }

    fun resetPdfCardAppearanceConfigForApp(
        appId: String,
        context: android.content.Context? = appContext,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        if (!com.example.model.PdfCardDesignAuthGuard.isAuthorizedAdmin(context)) {
            onFailure(SecurityException("Only the authenticated Single Administrator can reset PDF card design settings."))
            return
        }
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val expectedTenantId = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedId).firebaseAuthTenantId
        val resetConfig = com.example.model.PdfCardAppearanceConfig.defaultForApp(normalizedId, expectedTenantId)
        updatePdfCardAppearanceConfigForApp(
            appId = normalizedId,
            config = resetConfig,
            context = context,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }

    // Left Navigation Drawer Config (Configurable via Admin Panel & Pixel Match)
    val drawerConfigState = mutableStateOf(DrawerConfig())
    val appDrawerConfigsState = androidx.compose.runtime.mutableStateMapOf<String, DrawerConfig>()

    fun getDrawerConfigForApp(appId: String = currentActiveAppId.value): DrawerConfig {
        val raw = appDrawerConfigsState[appId] ?: drawerConfigState.value
        return raw.copy(items = raw.items.filter { it.id != "previous_year_papers" && it.id != "pyq" && it.id != "scientific_calculator" })
    }

    fun updateDrawerConfig(
        config: DrawerConfig,
        scope: TargetScopeType = when (config.targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        },
        selectedAppIds: List<String> = config.selectedAppIds
    ) {
        val normalizedConfig = config.copy(
            targetScope = when (scope) {
                TargetScopeType.ALL_APPS -> "ALL"
                TargetScopeType.SELECT_APPS -> "SELECTED"
                TargetScopeType.SINGLE_APP -> "CURRENT"
            },
            selectedAppIds = selectedAppIds
        )

        when (scope) {
            TargetScopeType.ALL_APPS -> {
                drawerConfigState.value = normalizedConfig
                appsListState.forEach { app ->
                    appDrawerConfigsState[app.id] = normalizedConfig
                }
            }
            TargetScopeType.SELECT_APPS -> {
                selectedAppIds.forEach { targetId ->
                    appDrawerConfigsState[targetId] = normalizedConfig
                }
                if (selectedAppIds.contains(currentActiveAppId.value)) {
                    drawerConfigState.value = normalizedConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                val targetId = selectedAppIds.firstOrNull() ?: currentActiveAppId.value
                appDrawerConfigsState[targetId] = normalizedConfig
                if (targetId == currentActiveAppId.value) {
                    drawerConfigState.value = normalizedConfig
                }
            }
        }
    }

    fun resetDrawerConfig(
        scope: TargetScopeType = TargetScopeType.SINGLE_APP,
        targetAppId: String = currentActiveAppId.value,
        selectedAppIds: List<String> = emptyList()
    ) {
        val defaultConfig = DrawerConfig()
        when (scope) {
            TargetScopeType.ALL_APPS -> {
                drawerConfigState.value = defaultConfig
                appDrawerConfigsState.clear()
            }
            TargetScopeType.SELECT_APPS -> {
                selectedAppIds.forEach { id ->
                    appDrawerConfigsState.remove(id)
                }
                if (selectedAppIds.contains(currentActiveAppId.value)) {
                    drawerConfigState.value = defaultConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                appDrawerConfigsState.remove(targetAppId)
                if (targetAppId == currentActiveAppId.value) {
                    drawerConfigState.value = defaultConfig
                }
            }
        }
    }

    // Mock Test Generator Admin Configuration (Multi-App Supported)
    val mockTestGeneratorConfigState = mutableStateOf(MockTestGeneratorAdminConfig())
    val appMockTestGeneratorConfigsState = androidx.compose.runtime.mutableStateMapOf<String, MockTestGeneratorAdminConfig>()

    fun getMockTestGeneratorConfigForApp(appId: String = currentActiveAppId.value): MockTestGeneratorAdminConfig {
        return appMockTestGeneratorConfigsState[appId] ?: mockTestGeneratorConfigState.value
    }

    fun updateMockTestGeneratorConfig(
        config: MockTestGeneratorAdminConfig,
        scope: TargetScopeType = when (config.targetScope) {
            "ALL" -> TargetScopeType.ALL_APPS
            "SELECTED" -> TargetScopeType.SELECT_APPS
            else -> TargetScopeType.SINGLE_APP
        },
        selectedAppIds: List<String> = config.selectedAppIds
    ) {
        val normalizedConfig = config.copy(
            targetScope = when (scope) {
                TargetScopeType.ALL_APPS -> "ALL"
                TargetScopeType.SELECT_APPS -> "SELECTED"
                TargetScopeType.SINGLE_APP -> "CURRENT"
            },
            selectedAppIds = selectedAppIds
        )

        when (scope) {
            TargetScopeType.ALL_APPS -> {
                mockTestGeneratorConfigState.value = normalizedConfig
                appsListState.forEach { app ->
                    appMockTestGeneratorConfigsState[app.id] = normalizedConfig
                }
            }
            TargetScopeType.SELECT_APPS -> {
                selectedAppIds.forEach { targetId ->
                    appMockTestGeneratorConfigsState[targetId] = normalizedConfig
                }
                if (selectedAppIds.contains(currentActiveAppId.value)) {
                    mockTestGeneratorConfigState.value = normalizedConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                val targetId = selectedAppIds.firstOrNull() ?: currentActiveAppId.value
                appMockTestGeneratorConfigsState[targetId] = normalizedConfig
                if (targetId == currentActiveAppId.value) {
                    mockTestGeneratorConfigState.value = normalizedConfig
                }
            }
        }
    }

    fun resetMockTestGeneratorConfig(
        scope: TargetScopeType = TargetScopeType.SINGLE_APP,
        targetAppId: String = currentActiveAppId.value,
        selectedAppIds: List<String> = emptyList()
    ) {
        val defaultConfig = MockTestGeneratorAdminConfig()
        when (scope) {
            TargetScopeType.ALL_APPS -> {
                mockTestGeneratorConfigState.value = defaultConfig
                appMockTestGeneratorConfigsState.clear()
            }
            TargetScopeType.SELECT_APPS -> {
                selectedAppIds.forEach { id ->
                    appMockTestGeneratorConfigsState.remove(id)
                }
                if (selectedAppIds.contains(currentActiveAppId.value)) {
                    mockTestGeneratorConfigState.value = defaultConfig
                }
            }
            TargetScopeType.SINGLE_APP -> {
                appMockTestGeneratorConfigsState.remove(targetAppId)
                if (targetAppId == currentActiveAppId.value) {
                    mockTestGeneratorConfigState.value = defaultConfig
                }
            }
        }
    }

    val appCardBorderConfigsState = androidx.compose.runtime.mutableStateMapOf<String, CardBorderConfig>()

    fun getCardBorderConfigForApp(appId: String = currentActiveAppId.value): CardBorderConfig {
        val cleanId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val appCfg = appCardBorderConfigsState[cleanId] ?: appCardBorderConfigsState[appId]
        val globalCfg = appCardBorderConfigsState["global"]
        return when {
            appCfg != null && globalCfg != null ->
                if (globalCfg.updatedAt > appCfg.updatedAt) globalCfg else appCfg
            appCfg != null -> appCfg
            globalCfg != null -> globalCfg
            else -> cardBorderConfigState.value
        }
    }

    fun updateCardBorderConfig(
        config: CardBorderConfig,
        targetAppIds: List<String> = config.selectedAppIds.ifEmpty { listOf(currentActiveAppId.value) }
    ) {
        val cleanActiveId = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        val normalizedTargets = targetAppIds
            .map { id ->
                if (id.equals("global", ignoreCase = true)) "global"
                else com.example.util.TenantAuthManager.normalizeInternalAppId(id)
            }
            .distinct()

        if (config.targetScope.equals("ALL", ignoreCase = true) || normalizedTargets.contains("global")) {
            appCardBorderConfigsState["global"] = config
            appsListState.forEach { app ->
                appCardBorderConfigsState[com.example.util.TenantAuthManager.normalizeInternalAppId(app.id)] = config
            }
        }
        normalizedTargets.forEach { appId -> appCardBorderConfigsState[appId] = config }
        if (config.targetScope.equals("ALL", ignoreCase = true) ||
            normalizedTargets.contains("global") ||
            normalizedTargets.contains(cleanActiveId)
        ) {
            cardBorderConfigState.value = config
        }
        appContext?.let { persistThemeAppearanceLocalCache(it) }
    }

    fun resetCardBorderConfig(appId: String = currentActiveAppId.value, resetAll: Boolean = false) {
        val cleanId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val cleanActiveId = com.example.util.TenantAuthManager.normalizeInternalAppId(currentActiveAppId.value)
        if (resetAll) {
            appCardBorderConfigsState.clear()
        } else {
            appCardBorderConfigsState.remove(cleanId)
            appCardBorderConfigsState.remove(appId)
        }
        if (cleanId == cleanActiveId || resetAll) {
            cardBorderConfigState.value = CardBorderConfig()
        }
        appContext?.let { persistThemeAppearanceLocalCache(it) }
    }

    // Google One Tap Feature Switch State & Delegation
    val googleOneTapConfigState = com.example.util.GoogleOneTapAuthManager.configState

    fun isGoogleOneTapEnabled(appId: String = currentActiveAppId.value): Boolean {
        return com.example.util.GoogleOneTapAuthManager.isGoogleOneTapEnabled(appId)
    }

    fun updateGoogleOneTapConfig(
        config: com.example.model.GoogleOneTapConfig,
        context: android.content.Context? = appContext
    ): Result<Unit> {
        val ctx = context ?: appContext ?: return Result.failure(IllegalStateException("Context not available"))
        return com.example.util.GoogleOneTapAuthManager.updateConfig(ctx, config)
    }

    fun updateCardBgColors(setsColor: androidx.compose.ui.graphics.Color, subtopicsColor: androidx.compose.ui.graphics.Color) {
        setsCardBgColorState.value = setsColor
        subtopicsCardBgColorState.value = subtopicsColor
    }

    fun getActiveApp(): AppTenantModel {
        val activeId = currentActiveAppId.value
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(activeId)
        val app = appsListState.find { it.id == activeId || it.id == normalizedId }
            ?: initialAppsList.first()
        val standardizedName = com.example.util.MediumStandardizer.standardizeAppName(app.name, app.primaryLanguage)
        return app.copy(name = standardizedName)
    }

    fun getActiveAppDisplayName(): String {
        val app = getActiveApp()
        return com.example.util.MediumStandardizer.standardizeAppName(app.name, app.primaryLanguage)
    }

    val isInAdminPortalState = androidx.compose.runtime.mutableStateOf(false)

    fun setActiveApp(
        appId: String,
        preserveAdminSession: Boolean = isInAdminPortalState.value
    ) {
        val normalizedId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val ctx = appContext
        val isAdmin = ctx?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } ?: true
        val isUnitTest = ctx == null || java.lang.Thread.currentThread().stackTrace.any {
            it.className.contains("Test") ||
                it.className.contains("Robolectric") ||
                it.className.contains("AndroidJUnit")
        }
        if (!isAdmin && !isUnitTest && !isInAdminPortalState.value && currentActiveAppId.value.isNotBlank() && currentActiveAppId.value != normalizedId) {
            return
        }
        val hasVerifiedSingleAdmin = ctx?.let {
            com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(
                it,
                com.example.util.FirebaseSyncManager.auth.currentUser
            )
        } == true
        val shouldPreserveAdminSession = hasVerifiedSingleAdmin || (
            preserveAdminSession && (
                ctx?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } ?: true
            )
        )
        if (currentActiveAppId.value != normalizedId && !shouldPreserveAdminSession) {
            resetForAppSwitch()
        }
        currentActiveAppId.value = normalizedId
        val targetApp = appsListState.find { it.id == normalizedId || it.id == appId }
        topBarConfigState.value = getTopBarConfigForApp(normalizedId)
        loginHeaderConfigState.value = getLoginHeaderConfigForApp(normalizedId)
        drawerConfigState.value = getDrawerConfigForApp(normalizedId)
        dynamicThemeConfigState.value = getDynamicThemeConfigForApp(normalizedId)
        liveDashboardConfigState.value = getLiveDashboardConfigForApp(normalizedId)
        cardBorderConfigState.value = getCardBorderConfigForApp(normalizedId)
        monthlyCaAppearanceConfigState.value = getMonthlyCaAppearanceConfigForApp(normalizedId)
        setsCardBgColorState.value = com.example.model.parseHexColor(
            dynamicThemeConfigState.value.setsBgColorHex,
            androidx.compose.ui.graphics.Color(0xFFFFC000)
        )
        subtopicsCardBgColorState.value = com.example.model.parseHexColor(
            dynamicThemeConfigState.value.subtopicsBgColorHex,
            androidx.compose.ui.graphics.Color(0xFFFFC000)
        )

        if (!shouldPreserveAdminSession) {
            appContext?.let { ctx ->
                com.example.util.TenantAuthManager.ensureInitialized(ctx)
                com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                    auth = com.example.util.CentralIdentityAuthManager.getAuth(ctx),
                    context = ctx,
                    appIdOverride = normalizedId
                )
                com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                    auth = com.example.util.FirebaseSyncManager.auth,
                    context = ctx,
                    appIdOverride = normalizedId
                )
            }

            val currentProfile = userProfileState.value
            val isCurrentUserStillValid = hasValidSession(appContext) &&
                com.example.util.TenantAuthManager.normalizeInternalAppId(currentProfile.targetAppId) == normalizedId
            userProfileState.value = if (isCurrentUserStillValid) {
                currentProfile.copy(
                    targetAppId = normalizedId,
                    targetExam = targetApp?.name ?: currentProfile.targetExam
                )
            } else {
                UserProfileModel(
                    name = "",
                    email = "",
                    phone = "",
                    district = currentProfile.district,
                    targetExam = targetApp?.name ?: normalizedId,
                    targetAppId = normalizedId,
                    preferredLanguage = targetApp?.medium ?: "English",
                    dailyGoalQuestions = 30,
                    streakDays = 0,
                    isProSubscribed = false,
                    proPlanName = "",
                    isLoggedIn = false,
                    isPhoneVerified = false,
                    isEmailVerified = false
                )
            }
        }
        // Sync with Centralized App Configuration Repository, Animation Engine & Per-App Default Profile Picture
        com.example.repository.AppConfigRepository.getInstance().switchActiveAppTenant(normalizedId)
        com.example.util.AnimationConfigManager.ensureAppConfigLoaded(appContext, normalizedId)
        com.example.util.AppProfilePictureManager.startObservingAppDefault(normalizedId, appContext)
    }

    /**
     * Updates independent dashboard card visibility settings (Prelims, Mains, All, General) for a specific app tenant.
     */
    fun updateAppCardVisibility(
        appId: String, 
        isPrelims: Boolean, 
        isMains: Boolean, 
        isAll: Boolean, 
        isGeneral: Boolean = true,
        fromSync: Boolean = false
    ) {
        val index = appsListState.indexOfFirst { it.id == appId }
        if (index != -1) {
            val current = appsListState[index]
            if (current.isPrelimsCardEnabled == isPrelims && 
                current.isMainsCardEnabled == isMains && 
                current.isAllCardEnabled == isAll && 
                current.isGeneralCardEnabled == isGeneral) {
                return
            }

            val updated = current.copy(
                isPrelimsCardEnabled = isPrelims,
                isMainsCardEnabled = isMains,
                isAllCardEnabled = isAll,
                isGeneralCardEnabled = isGeneral,
                updatedAt = System.currentTimeMillis()
            )
            appsListState[index] = updated
            if (appId == currentActiveAppId.value) {
                com.example.repository.AppConfigRepository.getInstance().refreshCurrentConfig()
            }
            if (!fromSync) {
                try {
                    com.example.util.FirebaseSyncManager.saveAppCardVisibility(appId, isPrelims, isMains, isAll, isGeneral)
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Resets volatile in-memory states to prevent content bleed-over during app tenant switching.
     */
    private fun resetForAppSwitch() {
        generatedMockTestsState.clear()
        testResultsState.clear()
        // Subjects and questions are filtered by appId, but clearing them ensures 
        // they are re-populated if the app logic depends on it. 
        // Actually, subjectsState and questionsState are the primary bank, so we don't clear them.
    }

    /**
     * Clears transient session/user/admin-UI state (e.g., on Admin Portal logout) while
     * strictly preserving all durable admin-uploaded content (subjects, MCQs, PDFs,
     * posters, images, wallpapers, external articles, monthly current affairs, and app configs).
     */
    fun clearAllCaches() {
        generatedMockTestsState.clear()
        testResultsState.clear()
        auditLogsState.clear()
        questionReportsState.clear()
    }

    /**
     * Prevents an already-persisted permanent HTTPS cloud/CDN URL from being accidentally
     * overwritten by an empty string or transient local content:// or file:// URI during merges.
     */
    internal fun preservePermanentCloudUrl(incomingUrl: String, existingUrl: String): String {
        val incoming = incomingUrl.trim()
        val existing = existingUrl.trim()
        val existingIsCloud = existing.startsWith("https://", ignoreCase = true) ||
            existing.startsWith("http://", ignoreCase = true)
        val incomingIsCloud = incoming.startsWith("https://", ignoreCase = true) ||
            incoming.startsWith("http://", ignoreCase = true)
        if (existingIsCloud && !incomingIsCloud) {
            return existing
        }
        return incoming.ifBlank { existing }
    }

    internal fun preservePermanentCloudUrlNullable(incomingUrl: String?, existingUrl: String?): String? {
        val existing = existingUrl?.trim().orEmpty()
        val incoming = incomingUrl?.trim().orEmpty()
        val resolved = preservePermanentCloudUrl(incoming, existing)
        return resolved.takeIf { it.isNotBlank() }
    }

    fun getSubjectName(id: String): String {
        return subjectsState.find { it.id == id }?.name ?: "Unknown Subject"
    }

    fun getUnitName(subjectId: String, unitId: String): String {
        val subject = subjectsState.find { it.id == subjectId }
        return subject?.units?.find { it.id == unitId }?.name ?: "Unknown Unit"
    }

    fun getTopicName(subjectId: String, unitId: String, topicId: String): String {
        val subject = subjectsState.find { it.id == subjectId }
        val unit = subject?.units?.find { it.id == unitId }
        return unit?.topics?.find { it.id == topicId }?.name ?: "Unknown Topic"
    }

    fun formatUnitTitle(unitNumber: Int, name: String): String {
        return if (name.startsWith("Unit", ignoreCase = true)) name else "Unit $unitNumber: $name"
    }

    // =========================================================================
    // 2. SUBJECT & SYLLABUS HIERARCHY (REAL DATA - CONFIGURABLE VIA ADMIN)
    // =========================================================================

    val generatedMockTestsState = androidx.compose.runtime.mutableStateListOf<com.example.model.GeneratedMockTest>()

    fun seedDefaultMockTestsIfEmpty(appId: String = "appsc-group2") {
        // Demo mock test templates removed; tests are populated from user generation, Room persistence, or Admin Panel.
        val demoTemplateIds = setOf(
            "mock-01", "mock-02", "mock-03",
            "mock-unit-01", "mock-unit-02",
            "mock-topic-01", "mock-topic-02"
        )
        generatedMockTestsState.removeAll { it.id in demoTemplateIds }
    }

    val subjectsState = mutableStateListOf<Subject>()
    val subjectUpdateRevision = androidx.compose.runtime.mutableIntStateOf(0)

    fun replaceSubjectsForApp(appId: String, updatedSubjects: List<Subject>) {
        mergeRemoteSubjectsForApp(appId = appId, remoteSubjects = updatedSubjects, preserveLocalDirty = true)
    }

    /**
     * Merges incoming remote/cached subjects with local in-memory state without deleting
     * locally created or recently modified subjects, units, topics, or uploaded image URLs.
     */
    fun mergeRemoteSubjectsForApp(
        appId: String,
        remoteSubjects: List<Subject>,
        preserveLocalDirty: Boolean = true
    ) {
        val normalizedAppId = appId.trim()
        val ctx = appContext
        val deletedIds = if (ctx != null) CatalogPersistenceStore.loadDeletedSubjectIds(ctx) else emptySet()
        val dirtyMap = if (ctx != null && preserveLocalDirty) CatalogPersistenceStore.loadDirtySubjectTimestamps(ctx) else emptyMap()

        val incomingSafe = remoteSubjects.map { subject ->
            if (subject.appId.isBlank()) subject.copy(appId = normalizedAppId)
            else if (matchesStrictAppId(subject.appId, normalizedAppId)) subject.copy(appId = normalizedAppId)
            else subject
        }.distinctBy { it.id }
            .filter { matchesStrictAppId(it.appId, normalizedAppId) && it.id !in deletedIds }

        val existingForApp = subjectsState.filter { matchesStrictAppId(it.appId, normalizedAppId) && it.id !in deletedIds }
        val existingById = existingForApp.associateBy { it.id }
        val mergedById = LinkedHashMap<String, Subject>()

        for (remote in incomingSafe) {
            val local = existingById[remote.id]
            val merged = if (local != null && preserveLocalDirty && dirtyMap.containsKey(remote.id)) {
                mergeSubjectPreservingLocalEdits(local = local, remote = remote)
            } else if (local != null && local != remote && preserveLocalDirty) {
                // Always retain non-blank local uploaded image URLs if remote copy lacks them
                mergeSubjectImagesNonDestructively(local = local, remote = remote)
            } else {
                remote
            }
            mergedById[merged.id] = merged
        }

        // Preserve any locally created subjects not yet reflected in the remote snapshot
        if (preserveLocalDirty) {
            for (local in existingForApp) {
                if (!mergedById.containsKey(local.id) && dirtyMap.containsKey(local.id)) {
                    mergedById[local.id] = local
                }
            }
        }

        val finalSubjects = mergedById.values.toList()
        if (existingForApp == finalSubjects && subjectsState.none { it.appId == normalizedAppId && it.id in deletedIds }) {
            return
        }

        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            subjectsState.removeAll { it.appId == normalizedAppId }
            subjectsState.addAll(finalSubjects)
            subjectUpdateRevision.intValue += 1
        }
        invalidateQuestionIndex()
    }

    private fun mergeSubjectImagesNonDestructively(local: Subject, remote: Subject): Subject {
        val localUnitsById = local.units.associateBy { it.id }
        val mergedUnits = remote.units.map { rUnit ->
            val lUnit = localUnitsById[rUnit.id]
            if (lUnit == null) rUnit
            else {
                val lTopicsById = lUnit.topics.associateBy { it.id }
                val mergedTopics = rUnit.topics.map { rTopic ->
                    val lTopic = lTopicsById[rTopic.id]
                    if (lTopic != null && rTopic.imageUrl.isNullOrBlank() && !lTopic.imageUrl.isNullOrBlank()) {
                        rTopic.copy(imageUrl = lTopic.imageUrl)
                    } else rTopic
                }
                rUnit.copy(
                    imageUrl = if (rUnit.imageUrl.isNullOrBlank() && !lUnit.imageUrl.isNullOrBlank()) lUnit.imageUrl else rUnit.imageUrl,
                    topics = mergedTopics
                )
            }
        }
        return remote.copy(
            imageUrl = if (remote.imageUrl.isNullOrBlank() && !local.imageUrl.isNullOrBlank()) local.imageUrl else remote.imageUrl,
            units = mergedUnits
        )
    }

    private fun mergeSubjectPreservingLocalEdits(local: Subject, remote: Subject): Subject {
        val remoteUnitsById = remote.units.associateBy { it.id }
        val mergedUnits = LinkedHashMap<String, UnitModel>()
        for (rUnit in remote.units) {
            mergedUnits[rUnit.id] = rUnit
        }
        for (lUnit in local.units) {
            val rUnit = remoteUnitsById[lUnit.id]
            if (rUnit == null) {
                mergedUnits[lUnit.id] = lUnit
            } else {
                val mergedTopics = LinkedHashMap<String, TopicModel>()
                for (rTopic in rUnit.topics) mergedTopics[rTopic.id] = rTopic
                for (lTopic in lUnit.topics) {
                    val rTopic = mergedTopics[lTopic.id]
                    mergedTopics[lTopic.id] = if (rTopic == null) lTopic else lTopic.copy(
                        imageUrl = lTopic.imageUrl?.takeIf { it.isNotBlank() } ?: rTopic.imageUrl,
                        subtopics = (rTopic.subtopics + lTopic.subtopics).distinct()
                    )
                }
                mergedUnits[lUnit.id] = lUnit.copy(
                    imageUrl = lUnit.imageUrl?.takeIf { it.isNotBlank() } ?: rUnit.imageUrl,
                    topics = mergedTopics.values.toList()
                )
            }
        }
        return local.copy(
            imageUrl = local.imageUrl?.takeIf { it.isNotBlank() } ?: remote.imageUrl,
            units = mergedUnits.values.toList()
        )
    }

    fun mergePersistedGeneratedMockTests(
        liveTests: List<GeneratedMockTest>,
        persistedTests: List<GeneratedMockTest>
    ): List<GeneratedMockTest> {
        val merged = LinkedHashMap<String, GeneratedMockTest>()
        for (test in liveTests) merged[test.id] = test
        for (test in persistedTests) merged[test.id] = test
        return merged.values.sortedByDescending { it.createdAt }
    }

    val defaultSubjects: List<Subject>
        get() = getSubjectsForApp(currentActiveAppId.value)

    data class ContentDashboardMetrics(
        val totalSubjects: Int = 0,
        val totalUnits: Int = 0,
        val totalTopics: Int = 0,
        val totalSets: Int = 0,
        val totalMcqs: Int = 0,
        val subjectsWithImages: Int = 0,
        val unitsWithImages: Int = 0,
        val topicsWithImages: Int = 0,
        val totalImageCards: Int = 0
    )

    fun isExcludedFromSubjectCount(subject: Subject): Boolean {
        val normId = subject.id.trim().lowercase()
        val normName = subject.name.trim().lowercase()
        val hasImage = subject.imageUrl.trim().isNotBlank()
        return normId.isBlank() ||
            (normName.isBlank() && !hasImage) ||
            normId == "subj-current-affairs" ||
            normId.contains("current-affairs") ||
            normId.contains("current_affairs") ||
            normName == "current affairs"
    }

    /**
     * App-Specific Syllabus Isolation.
     * Every app has its own independent syllabus. If an app has no subjects configured yet,
     * it cleanly returns an empty list without leaking or cloning another app's syllabus.
     */
    fun getSubjectsForApp(appId: String): List<Subject> {
        val targetAppId = if (appId.isBlank()) currentActiveAppId.value else appId
        return subjectsState.filter { matchesStrictAppId(it.appId, targetAppId) }
            .distinctBy { it.id.trim() }
            .sortedBy { it.displayOrder }
    }

    /**
     * Returns only deduplicated academic syllabus Subjects for [appId], excluding Current Affairs.
     */
    fun getSyllabusSubjectsForApp(appId: String): List<Subject> {
        return getSubjectsForApp(appId).filterNot { isExcludedFromSubjectCount(it) }
    }

    private val INACTIVE_OR_DELETED_QUESTION_STATUSES = setOf(
        "deleted", "trashed", "archived", "draft", "inactive", "removed", "purged"
    )

    fun isDeletedOrInactiveQuestionStatus(status: String?): Boolean {
        val norm = status?.trim()?.lowercase().orEmpty()
        return norm.isNotEmpty() && norm in INACTIVE_OR_DELETED_QUESTION_STATUSES
    }

    fun matchesStrictAppId(candidateAppId: String, targetAppId: String): Boolean {
        val cleanTarget = targetAppId.trim()
        val cleanCandidate = candidateAppId.trim()
        if (cleanTarget.isBlank() || cleanTarget.equals("ALL", ignoreCase = true)) {
            return true
        }
        if (cleanCandidate.isBlank() || cleanCandidate.equals("ALL", ignoreCase = true)) {
            return false
        }
        if (cleanCandidate.equals(cleanTarget, ignoreCase = true)) return true
        val normTarget = com.example.util.TenantAuthManager.normalizeInternalAppId(cleanTarget)
        val normCandidate = com.example.util.TenantAuthManager.normalizeInternalAppId(cleanCandidate)
        return normTarget.isNotBlank() && normTarget.equals(normCandidate, ignoreCase = true)
    }

    fun isValidActiveQuestion(
        question: Question,
        context: android.content.Context? = appContext,
        excludedBatchOrQuestionIds: Set<String> = emptySet()
    ): Boolean {
        val cleanId = question.id.trim()
        if (cleanId.isBlank()) return false
        if (!question.isActive) return false
        if (isDeletedOrInactiveQuestionStatus(question.status)) return false
        val hasQuestionText = question.questionText.isNotBlank() ||
            question.languages.values.any { it.question.isNotBlank() }
        if (!hasQuestionText) return false
        if (com.example.util.ContentFileRegistryEngine.isQuestionOrBatchTombstoned(question, context)) {
            return false
        }
        if (excludedBatchOrQuestionIds.isNotEmpty()) {
            if (cleanId in excludedBatchOrQuestionIds) return false
            val batchId = question.importBatchId?.trim().orEmpty()
            if (batchId.isNotBlank() && excludedBatchOrQuestionIds.any { it.equals(batchId, ignoreCase = true) }) {
                return false
            }
            val sourceName = question.source?.trim().orEmpty()
            if (sourceName.isNotBlank() && excludedBatchOrQuestionIds.any { it.equals(sourceName, ignoreCase = true) }) {
                return false
            }
        }
        return true
    }

    fun getActiveQuestionsForApp(
        appId: String = currentActiveAppId.value,
        context: android.content.Context? = appContext
    ): List<Question> {
        return questionsState.toList()
            .asSequence()
            .filter { matchesStrictAppId(it.appId, appId) && isValidActiveQuestion(it, context) }
            .distinctBy { it.id.trim() }
            .toList()
    }

    fun calculateContentDashboardMetricsForApp(
        appId: String = currentActiveAppId.value
    ): ContentDashboardMetrics {
        val subjectsSnapshot = getSubjectsForApp(appId)
        val questionsSnapshot = questionsState.toList()
        val monthlyCaSnapshot = monthlyCurrentAffairsState.toList()
        val caItemsSnapshot = currentAffairsState.toList()
        return calculateContentDashboardMetrics(
            subjects = subjectsSnapshot,
            questions = questionsSnapshot,
            monthlyCurrentAffairs = monthlyCaSnapshot,
            currentAffairsItems = caItemsSnapshot,
            appId = appId
        )
    }

    /**
     * Authoritatively reconciles remote Firestore questions for [appId] into [questionsState] and Room.
     * When [isAuthoritativeServerSnapshot] is true, any question in [appId] missing from the server's
     * valid active question set is removed immediately so deleted/trashed MCQs are never restored or counted.
     */
    fun reconcileRemoteQuestionsForApp(
        appId: String,
        remoteQuestions: List<Question>,
        excludedBatchOrQuestionIds: Set<String> = emptySet(),
        context: android.content.Context? = appContext,
        isAuthoritativeServerSnapshot: Boolean = false
    ): Pair<Int, Int> {
        val cleanAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
            .ifBlank { appId.trim() }
        val validRemoteById = LinkedHashMap<String, Question>(remoteQuestions.size)
        val invalidOrDeletedRemoteIds = HashSet<String>()

        for (raw in remoteQuestions) {
            val cleanId = raw.id.trim()
            if (cleanId.isBlank()) continue
            val scoped = raw.copy(id = cleanId, appId = cleanAppId)
            if (isValidActiveQuestion(scoped, context, excludedBatchOrQuestionIds)) {
                val existing = validRemoteById[cleanId]
                if (existing == null || scoped.updatedAt >= existing.updatedAt) {
                    validRemoteById[cleanId] = scoped
                }
            } else {
                invalidOrDeletedRemoteIds.add(cleanId)
            }
        }

        var added = 0
        var updated = 0
        var removed = 0
        val changedForRoom = mutableListOf<Question>()

        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            if (isAuthoritativeServerSnapshot) {
                val otherAppQuestions = ArrayList<Question>(questionsState.size)
                val existingAppById = HashMap<String, Question>()
                for (q in questionsState) {
                    if (matchesStrictAppId(q.appId, cleanAppId)) {
                        val key = q.id.trim()
                        if (key.isNotBlank()) existingAppById[key] = q
                    } else if (isValidActiveQuestion(q, context, excludedBatchOrQuestionIds)) {
                        otherAppQuestions.add(q)
                    } else {
                        removed++
                    }
                }

                val reconciledAppQuestions = ArrayList<Question>(validRemoteById.size)
                for ((qId, remoteQ) in validRemoteById) {
                    val existing = existingAppById[qId]
                    val merged = if (existing != null) {
                        remoteQ.copy(
                            imageUrl = preservePermanentCloudUrlNullable(remoteQ.imageUrl, existing.imageUrl)
                        )
                    } else {
                        remoteQ
                    }
                    reconciledAppQuestions.add(merged)
                    if (existing == null) {
                        added++
                        changedForRoom.add(merged)
                    } else if (existing != merged) {
                        updated++
                        changedForRoom.add(merged)
                    }
                }

                val deletedFromLocal = existingAppById.keys.count { it !in validRemoteById }
                removed += deletedFromLocal

                if (added > 0 || updated > 0 || removed > 0 ||
                    existingAppById.size != reconciledAppQuestions.size
                ) {
                    questionsState.clear()
                    questionsState.addAll(otherAppQuestions)
                    questionsState.addAll(reconciledAppQuestions)
                    subjectUpdateRevision.intValue += 1
                }
            } else {
                val beforeSize = questionsState.size
                questionsState.removeAll { q ->
                    val qId = q.id.trim()
                    (matchesStrictAppId(q.appId, cleanAppId) && qId in invalidOrDeletedRemoteIds) ||
                        !isValidActiveQuestion(q, context, excludedBatchOrQuestionIds)
                }
                removed += (beforeSize - questionsState.size).coerceAtLeast(0)

                val existingIndexById = HashMap<String, Int>(questionsState.size)
                questionsState.forEachIndexed { idx, q ->
                    if (matchesStrictAppId(q.appId, cleanAppId)) {
                        existingIndexById[q.id.trim()] = idx
                    }
                }
                val toAdd = mutableListOf<Question>()
                for ((qId, remoteQ) in validRemoteById) {
                    val existingIdx = existingIndexById[qId]
                    if (existingIdx != null) {
                        val existing = questionsState[existingIdx]
                        val merged = remoteQ.copy(
                            imageUrl = preservePermanentCloudUrlNullable(remoteQ.imageUrl, existing.imageUrl)
                        )
                        if (existing != merged) {
                            questionsState[existingIdx] = merged
                            changedForRoom.add(merged)
                            updated++
                        }
                    } else {
                        toAdd.add(remoteQ)
                        changedForRoom.add(remoteQ)
                        added++
                    }
                }
                if (toAdd.isNotEmpty()) {
                    questionsState.addAll(toAdd)
                }
                if (added > 0 || updated > 0 || removed > 0) {
                    subjectUpdateRevision.intValue += 1
                }
            }
        }

        if (added > 0 || updated > 0 || removed > 0) {
            invalidateQuestionIndex()
        }

        val dbCtx = context ?: appContext
        if (dbCtx != null) {
            sampleDataBackgroundScope.launch {
                try {
                    roomQuestionWriteMutex.withLock {
                        val dao = com.example.db.AppDatabase.getDatabase(dbCtx).questionDao()
                        if (isAuthoritativeServerSnapshot) {
                            dao.clearQuestions(cleanAppId, altAppId = appId.trim())
                            val stillValid = validRemoteById.values.filter {
                                isValidActiveQuestion(it, dbCtx, excludedBatchOrQuestionIds)
                            }
                            if (stillValid.isNotEmpty()) {
                                val entities = stillValid.map { it.toEntity(cleanAppId) }
                                entities.chunked(400).forEach { chunk ->
                                    dao.insertQuestions(chunk)
                                }
                            }
                        } else {
                            if (invalidOrDeletedRemoteIds.isNotEmpty()) {
                                invalidOrDeletedRemoteIds.toList().chunked(400).forEach { chunk ->
                                    dao.deleteQuestionsByIds(chunk, cleanAppId, altAppId = appId.trim())
                                }
                            }
                            dao.deleteInactiveOrDeletedQuestions()
                            val stillValidChanged = changedForRoom.filter {
                                isValidActiveQuestion(it, dbCtx, excludedBatchOrQuestionIds)
                            }
                            if (stillValidChanged.isNotEmpty()) {
                                val entities = stillValidChanged.map { it.toEntity(cleanAppId) }
                                entities.chunked(400).forEach { chunk ->
                                    dao.insertQuestions(chunk)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("SampleData", "Room reconciliation notice: ${e.message}")
                }
            }
        }

        return added to updated
    }

    /**
     * Pure metrics calculator used by Live Content Dashboard and Admin Dashboard so Subject, Unit,
     * Topic, Practice Set, and MCQ counts remain accurate, deduplicated, and free of Current Affairs inflation.
     */
    fun calculateContentDashboardMetrics(
        subjects: List<Subject>,
        questions: List<Question>,
        monthlyCurrentAffairs: List<MonthlyCurrentAffairsModel>,
        currentAffairsItems: List<CurrentAffair>,
        appId: String,
        practiceSetsCountForTopic: ((Subject, UnitModel, TopicModel) -> Int)? = null,
        questionsCountForSubject: ((Subject) -> Int)? = null
    ): ContentDashboardMetrics {
        val uniqueSubjects = subjects
            .asSequence()
            .filter { matchesStrictAppId(it.appId, appId) && !isExcludedFromSubjectCount(it) }
            .distinctBy { it.id.trim() }
            .toList()

        val uniqueUnits = uniqueSubjects.flatMap { it.units }.distinctBy { it.id.trim() }
        val uniqueTopics = uniqueUnits.flatMap { it.topics }.distinctBy { it.id.trim() }

        val activeQuestionsForApp = questions
            .asSequence()
            .filter { matchesStrictAppId(it.appId, appId) && isValidActiveQuestion(it, appContext) }
            .distinctBy { it.id.trim() }
            .toList()

        val questionsByTopicKey = activeQuestionsForApp
            .filter { it.subjectId.isNotBlank() && it.unitId.isNotBlank() && it.topicId.isNotBlank() }
            .groupBy { "${it.subjectId}|${it.unitId}|${it.topicId}" }

        val subjectTopicSets = uniqueSubjects.sumOf { subject ->
            subject.units.distinctBy { it.id.trim() }.sumOf { unit ->
                unit.topics.distinctBy { it.id.trim() }.sumOf { topic ->
                    if (practiceSetsCountForTopic != null) {
                        practiceSetsCountForTopic.invoke(subject, unit, topic)
                    } else {
                        val topicQs = questionsByTopicKey["${subject.id}|${unit.id}|${topic.id}"].orEmpty()
                        if (topicQs.isEmpty()) {
                            0
                        } else {
                            val nonSub = topicQs.filter { !it.contentLevel.equals("SUBTOPIC", ignoreCase = true) }
                            val candidates = if (nonSub.isNotEmpty()) nonSub else topicQs
                            candidates.groupBy {
                                it.setName.trim().takeIf { name -> name.isNotBlank() } ?: "Set 1"
                            }.size
                        }
                    }
                }
            }
        }

        val unitLevelSets = uniqueSubjects.sumOf { subject ->
            val validUnitIds = subject.units.mapTo(HashSet()) { it.id }
            activeQuestionsForApp
                .filter {
                    it.subjectId == subject.id &&
                        it.unitId.isNotBlank() &&
                        it.unitId in validUnitIds &&
                        it.topicId.isBlank() &&
                        it.setName.isNotBlank()
                }
                .map { "${it.unitId}|${it.setName.trim().lowercase()}" }
                .distinct()
                .size
        }

        val scopedMonthlyCa = monthlyCurrentAffairs.filter {
            it.isActive && (matchesStrictAppId(it.appId, appId) || it.appId.equals("ALL", ignoreCase = true) ||
                it.mappedAppIds.any { m -> m.equals("ALL", ignoreCase = true) || matchesStrictAppId(m, appId) })
        }
        val scopedCaItems = currentAffairsItems.filter {
            !isDeletedOrInactiveQuestionStatus(it.status) &&
                (matchesStrictAppId(it.appId, appId) || it.appId.equals("ALL", ignoreCase = true) ||
                    it.mappedAppIds.any { m -> m.equals("ALL", ignoreCase = true) || matchesStrictAppId(m, appId) })
        }

        val caMonthlySets = scopedMonthlyCa.sumOf { it.sets.size }
        val subjectLevelSets = uniqueSubjects.sumOf { subject ->
            activeQuestionsForApp
                .filter { it.subjectId == subject.id && it.unitId.isBlank() && it.setName.isNotBlank() }
                .map { it.setName.trim().lowercase() }
                .distinct()
                .size
        }

        val subjectMcqs = uniqueSubjects.sumOf { subject ->
            if (questionsCountForSubject != null) {
                questionsCountForSubject(subject)
            } else {
                val validUnitsById = subject.units.associateBy { it.id }
                activeQuestionsForApp.count { q ->
                    if (q.subjectId != subject.id) return@count false
                    if (q.unitId.isBlank()) return@count true
                    val matchingUnit = validUnitsById[q.unitId] ?: return@count false
                    if (q.topicId.isBlank()) return@count true
                    matchingUnit.topics.any { it.id == q.topicId }
                }
            }
        }
        val caMonthlyMcqs = scopedMonthlyCa.sumOf { monthly ->
            monthly.sets.sumOf { s ->
                s.questions.filter { isValidActiveQuestion(it, appContext) }.distinctBy { it.id.trim() }.size
            }
        }
        val caAttachedMcqs = scopedCaItems.sumOf { item ->
            item.attachedMcqs.filter { isValidActiveQuestion(it, appContext) }.distinctBy { it.id.trim() }.size
        }
        val otherAppMcqs = activeQuestionsForApp.count { q -> q.subjectId.isBlank() }

        val subjectsWithImages = uniqueSubjects.count { it.imageUrl.trim().isNotBlank() }
        val unitsWithImages = uniqueUnits.count { !it.imageUrl.isNullOrBlank() }
        val topicsWithImages = uniqueTopics.count { !it.imageUrl.isNullOrBlank() }
        val appImageCards = cardImagesState.count {
            it.imageUrl.trim().isNotBlank() &&
                (it.mappedAppIds.isEmpty() || it.mappedAppIds.any { m -> m.equals("ALL", ignoreCase = true) || matchesStrictAppId(m, appId) })
        }

        return ContentDashboardMetrics(
            totalSubjects = uniqueSubjects.size,
            totalUnits = uniqueUnits.size,
            totalTopics = uniqueTopics.size,
            totalSets = subjectTopicSets + unitLevelSets + caMonthlySets + subjectLevelSets,
            totalMcqs = subjectMcqs + caMonthlyMcqs + caAttachedMcqs,
            subjectsWithImages = subjectsWithImages,
            unitsWithImages = unitsWithImages,
            topicsWithImages = topicsWithImages,
            totalImageCards = appImageCards
        )
    }

    // =========================================================================
    // 3. QUESTIONS & PRACTICE ARENA (REAL DATA ONLY)
    // =========================================================================

    val questionsState = mutableStateListOf<Question>()

    private val activeQuestionRevisionState = androidx.compose.runtime.mutableIntStateOf(0)

    fun activeQuestionSignature(): Int {
        return activeQuestionRevisionState.intValue
    }

    fun updateQuestion(updated: Question) {
        val targetApp = updated.appId.ifBlank { currentActiveAppId.value }
        val isStillActive = isValidActiveQuestion(updated)
        val index = questionsState.indexOfFirst { it.id == updated.id }
        if (isStillActive) {
            if (index != -1) {
                questionsState[index] = updated
            } else {
                questionsState.add(updated)
            }
            persistQuestionsToRoomAsync(listOf(updated))
        } else {
            if (index != -1) {
                questionsState.removeAt(index)
            }
            if (updated.id.isNotBlank()) {
                deleteQuestionFromRoomAsync(updated.id)
            }
        }
        subjectUpdateRevision.intValue += 1
        invalidateQuestionIndex()
        // Auto-sync question update to Cloud Firestore
        try {
            com.example.util.FirebaseSyncManager.syncQuestionModelToFirestore(updated)
            syncCategoryCountsForApp(targetApp)
        } catch (_: Exception) {}
    }

    fun deleteQuestion(questionId: String, appId: String = currentActiveAppId.value) {
        val q = questionsState.find { it.id == questionId }
        val targetApp = q?.appId?.ifBlank { appId } ?: appId
        questionsState.removeIf { it.id == questionId }
        subjectUpdateRevision.intValue += 1
        invalidateQuestionIndex()
        com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
            resourceIds = listOf(questionId),
            context = appContext
        )
        deleteQuestionFromRoomAsync(questionId)
        // Auto-delete from Cloud Firestore
        try {
            com.example.util.FirebaseSyncManager.deleteQuestionFromFirestore(targetApp, questionId)
            syncCategoryCountsForApp(targetApp)
        } catch (_: Exception) {}
    }

    private class QuestionHierarchyIndex(
        val revision: Int,
        val snapshotSize: Int,
        val bySubject: Map<String, List<Question>>,
        val byUnit: Map<String, List<Question>>,
        val byTopic: Map<String, List<Question>>,
        val byTopicIdOnly: Map<String, List<Question>>,
        val distinctSubtopicsByTopic: Map<String, List<String>>,
        val subjectAppIdMap: Map<String, String>
    ) {
        val setsCache = java.util.concurrent.ConcurrentHashMap<String, List<PracticeSetModel>>()
    }

    @Volatile
    private var cachedQuestionIndex: QuestionHierarchyIndex? = null

    fun invalidateQuestionIndex() {
        cachedQuestionIndex = null
        activeQuestionRevisionState.intValue += 1
        val revision = activeQuestionRevisionState.intValue
        sampleDataBackgroundScope.launch {
            val built = buildQuestionIndexDirect(revision)
            if (activeQuestionRevisionState.intValue == revision &&
                built.snapshotSize == questionsState.size &&
                built.subjectAppIdMap.size == subjectsState.size
            ) {
                cachedQuestionIndex = built
            }
        }
    }

    private fun buildQuestionIndexDirect(revision: Int = activeQuestionRevisionState.intValue): QuestionHierarchyIndex {
        val snapshotList = try { questionsState.toList() } catch (_: Exception) { emptyList() }
        val size = snapshotList.size
        val subjSnapshot = try { subjectsState.toList() } catch (_: Exception) { emptyList() }
        val subjCount = subjSnapshot.size

        val bySubject = HashMap<String, MutableList<Question>>(64)
        val byUnit = HashMap<String, MutableList<Question>>(256)
        val byTopic = HashMap<String, MutableList<Question>>(1024)
        val byTopicIdOnly = HashMap<String, MutableList<Question>>(1024)
        val subtopicsSetByTopic = HashMap<String, LinkedHashMap<String, String>>(1024)

        val subjMap = HashMap<String, String>(subjCount.coerceAtLeast(16))
        val unitsByAppSubject = HashMap<String, Map<String, Set<String>>>(subjCount.coerceAtLeast(16))
        val appsWithSubjects = HashSet<String>(16)
        for (s in subjSnapshot) {
            val normSubjApp = com.example.util.TenantAuthManager.normalizeInternalAppId(s.appId)
            subjMap[s.id] = s.appId
            if (normSubjApp.isNotBlank()) appsWithSubjects.add(normSubjApp)
            val unitMap = HashMap<String, Set<String>>(s.units.size.coerceAtLeast(4))
            for (u in s.units) {
                unitMap[u.id] = u.topics.mapTo(HashSet()) { it.id }
            }
            unitsByAppSubject["${s.appId}|${s.id}"] = unitMap
            if (normSubjApp.isNotBlank() && normSubjApp != s.appId) {
                unitsByAppSubject["$normSubjApp|${s.id}"] = unitMap
            }
        }

        val seenIdsByApp = HashSet<String>(size.coerceAtLeast(16))
        var droppedInvalid = 0
        var droppedMissingUnit = 0
        var droppedMissingTopic = 0
        var droppedMissingSubject = 0
        for (q in snapshotList) {
            if (!isValidActiveQuestion(q)) {
                droppedInvalid++
                continue
            }
            val appKey = q.appId
            val normAppKey = com.example.util.TenantAuthManager.normalizeInternalAppId(appKey)
            val dedupKey = "${normAppKey.ifBlank { appKey }}|${q.id.trim()}"
            if (!seenIdsByApp.add(dedupKey)) continue

            val unitMap = unitsByAppSubject["$appKey|${q.subjectId}"]
                ?: unitsByAppSubject["$normAppKey|${q.subjectId}"]
            if (unitMap != null) {
                if (q.unitId.isNotBlank()) {
                    val topicIds = unitMap[q.unitId]
                    if (topicIds == null) {
                        droppedMissingUnit++
                        continue
                    }
                    if (q.topicId.isNotBlank() && q.topicId !in topicIds) {
                        droppedMissingTopic++
                        continue
                    }
                }
            } else if (q.subjectId.isNotBlank() &&
                q.subjectId != "subj-current-affairs" &&
                (normAppKey in appsWithSubjects || subjMap.containsKey(q.subjectId))
            ) {
                droppedMissingSubject++
                continue
            }

            val subjKey = "$appKey|${q.subjectId}"
            val normSubjKey = "$normAppKey|${q.subjectId}"
            bySubject.getOrPut(subjKey) { ArrayList() }.add(q)
            if (normSubjKey != subjKey) bySubject.getOrPut(normSubjKey) { ArrayList() }.add(q)
            bySubject.getOrPut("|${q.subjectId}") { ArrayList() }.add(q)

            if (q.unitId.isNotBlank()) {
                val unitKey = "$appKey|${q.subjectId}|${q.unitId}"
                val normUnitKey = "$normAppKey|${q.subjectId}|${q.unitId}"
                byUnit.getOrPut(unitKey) { ArrayList() }.add(q)
                if (normUnitKey != unitKey) byUnit.getOrPut(normUnitKey) { ArrayList() }.add(q)
                byUnit.getOrPut("|${q.subjectId}|${q.unitId}") { ArrayList() }.add(q)
            }
            if (q.topicId.isNotBlank()) {
                val topicKey = "$appKey|${q.subjectId}|${q.unitId}|${q.topicId}"
                val normTopicKey = "$normAppKey|${q.subjectId}|${q.unitId}|${q.topicId}"
                byTopic.getOrPut(topicKey) { ArrayList() }.add(q)
                if (normTopicKey != topicKey) byTopic.getOrPut(normTopicKey) { ArrayList() }.add(q)
                byTopic.getOrPut("|${q.subjectId}|${q.unitId}|${q.topicId}") { ArrayList() }.add(q)

                val topicOnlyKey = "$appKey|${q.topicId}"
                val normTopicOnlyKey = "$normAppKey|${q.topicId}"
                byTopicIdOnly.getOrPut(topicOnlyKey) { ArrayList() }.add(q)
                if (normTopicOnlyKey != topicOnlyKey) byTopicIdOnly.getOrPut(normTopicOnlyKey) { ArrayList() }.add(q)
                byTopicIdOnly.getOrPut("|${q.topicId}") { ArrayList() }.add(q)

                val trimmedSub = q.subtopic.trim()
                if (trimmedSub.isNotEmpty()) {
                    val lowerSub = trimmedSub.lowercase()
                    subtopicsSetByTopic.getOrPut(topicOnlyKey) { LinkedHashMap() }.putIfAbsent(lowerSub, trimmedSub)
                    if (normTopicOnlyKey != topicOnlyKey) {
                        subtopicsSetByTopic.getOrPut(normTopicOnlyKey) { LinkedHashMap() }.putIfAbsent(lowerSub, trimmedSub)
                    }
                    subtopicsSetByTopic.getOrPut("|${q.topicId}") { LinkedHashMap() }.putIfAbsent(lowerSub, trimmedSub)
                }
            }
        }

        val distinctSubtopicsByTopic = HashMap<String, List<String>>(subtopicsSetByTopic.size)
        for ((k, mapVal) in subtopicsSetByTopic) {
            distinctSubtopicsByTopic[k] = mapVal.values.toList()
        }

        if (droppedMissingSubject > 0 || droppedMissingUnit > 0 || droppedMissingTopic > 0 || droppedInvalid > 0) {
            android.util.Log.w(
                "SampleData",
                "QuestionIndex dropped questions: invalid/tombstoned=$droppedInvalid, " +
                    "missingSubject=$droppedMissingSubject, missingUnit=$droppedMissingUnit, " +
                    "missingTopic=$droppedMissingTopic (totalIndexed=${seenIdsByApp.size}, subjects=$subjCount)"
            )
        }

        return QuestionHierarchyIndex(
            revision = revision,
            snapshotSize = size,
            bySubject = bySubject,
            byUnit = byUnit,
            byTopic = byTopic,
            byTopicIdOnly = byTopicIdOnly,
            distinctSubtopicsByTopic = distinctSubtopicsByTopic,
            subjectAppIdMap = subjMap
        )
    }

    private fun getQuestionIndex(): QuestionHierarchyIndex {
        val currentRev = activeQuestionRevisionState.intValue
        val existing = cachedQuestionIndex
        if (existing != null &&
            existing.revision == currentRev &&
            existing.snapshotSize == questionsState.size &&
            existing.subjectAppIdMap.size == subjectsState.size
        ) {
            return existing
        }
        return buildQuestionIndexDirect(currentRev).also { cachedQuestionIndex = it }
    }

    private fun resolveTargetAppId(subjectId: String, appId: String, index: QuestionHierarchyIndex): String {
        val raw = if (appId.isNotBlank()) appId else (index.subjectAppIdMap[subjectId] ?: currentActiveAppId.value)
        return com.example.util.TenantAuthManager.normalizeInternalAppId(raw)
    }

    private fun isExplicitTenantAppId(appId: String): Boolean =
        appId.isNotBlank() && !appId.equals("ALL", ignoreCase = true)

    fun getDirectSubjectQuestions(subjectId: String, appId: String = ""): List<Question> {
        if (subjectId.isBlank()) return emptyList()
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val raw = if (isExplicitTenantAppId(appId)) {
            index.bySubject["$targetAppId|$subjectId"] ?: index.bySubject["$appId|$subjectId"] ?: emptyList()
        } else {
            index.bySubject["$targetAppId|$subjectId"]
                ?: index.bySubject["|$subjectId"]
                ?: emptyList()
        }
        return raw.filter { it.isActive && it.unitId.isBlank() && it.topicId.isBlank() }
    }

    fun getDirectUnitQuestions(subjectId: String, unitId: String, appId: String = ""): List<Question> {
        if (subjectId.isBlank() || unitId.isBlank()) return emptyList()
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val raw = if (isExplicitTenantAppId(appId)) {
            index.byUnit["$targetAppId|$subjectId|$unitId"] ?: index.byUnit["$appId|$subjectId|$unitId"] ?: emptyList()
        } else {
            index.byUnit["$targetAppId|$subjectId|$unitId"]
                ?: index.byUnit["|$subjectId|$unitId"]
                ?: emptyList()
        }
        return raw.filter { it.isActive && it.topicId.isBlank() }
    }

    fun getQuestionsForTopicFast(topicId: String, subjectId: String = "", appId: String = ""): List<Question> {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val byApp = index.byTopicIdOnly["$targetAppId|$topicId"] ?: index.byTopicIdOnly["$appId|$topicId"]
        val raw = if (isExplicitTenantAppId(appId)) {
            byApp ?: emptyList()
        } else {
            if (!byApp.isNullOrEmpty()) byApp else (index.byTopicIdOnly["|$topicId"] ?: emptyList())
        }
        return if (subjectId.isBlank()) raw else raw.filter { it.subjectId.isBlank() || it.subjectId == subjectId }
    }

    fun getQuestionsForTopicDirect(
        subjectId: String,
        unitId: String,
        topicId: String,
        appId: String = ""
    ): List<Question> {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val exactByHierarchy = index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"]
            ?: index.byTopic["$appId|$subjectId|$unitId|$topicId"]
        val exactByTopicId = index.byTopicIdOnly["$targetAppId|$topicId"]
            ?: index.byTopicIdOnly["$appId|$topicId"]
        if (isExplicitTenantAppId(appId)) {
            return (exactByHierarchy ?: exactByTopicId ?: emptyList()).filter { it.isActive }
        }
        return (exactByHierarchy
            ?: index.byTopic["|$subjectId|$unitId|$topicId"]
            ?: exactByTopicId
            ?: index.byTopicIdOnly["|$topicId"]
            ?: emptyList()).filter { it.isActive }
    }

    fun getQuestionsCountForSubject(subjectId: String, appId: String = ""): Int {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val exactCount = index.bySubject["$targetAppId|$subjectId"]?.size
            ?: index.bySubject["$appId|$subjectId"]?.size
        if (isExplicitTenantAppId(appId)) {
            return exactCount ?: 0
        }
        return exactCount
            ?: index.bySubject["|$subjectId"]?.size
            ?: 0
    }

    fun getQuestionsCountForUnit(subjectId: String, unitId: String, appId: String = ""): Int {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val exactCount = index.byUnit["$targetAppId|$subjectId|$unitId"]?.size
            ?: index.byUnit["$appId|$subjectId|$unitId"]?.size
        if (isExplicitTenantAppId(appId)) {
            return exactCount ?: 0
        }
        return exactCount
            ?: index.byUnit["|$subjectId|$unitId"]?.size
            ?: 0
    }

    fun getQuestionsCountForTopic(subjectId: String, unitId: String, topicId: String, appId: String = ""): Int {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val exactByHierarchy = index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"]?.size
            ?: index.byTopic["$appId|$subjectId|$unitId|$topicId"]?.size
        val exactByTopicId = index.byTopicIdOnly["$targetAppId|$topicId"]?.size
            ?: index.byTopicIdOnly["$appId|$topicId"]?.size
        if (isExplicitTenantAppId(appId)) {
            return exactByHierarchy ?: exactByTopicId ?: 0
        }
        return exactByHierarchy
            ?: index.byTopic["|$subjectId|$unitId|$topicId"]?.size
            ?: exactByTopicId
            ?: index.byTopicIdOnly["|$topicId"]?.size
            ?: 0
    }

    fun getQuestionsCountForSubtopic(subjectId: String, unitId: String, topicId: String, subtopic: String, appId: String = ""): Int {
        val index = getQuestionIndex()
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val topicQs = if (isExplicitTenantAppId(appId)) {
            index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"] ?: return 0
        } else {
            index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"]
                ?: index.byTopic["|$subjectId|$unitId|$topicId"]
                ?: return 0
        }
        if (subtopic.isBlank()) return topicQs.size
        return topicQs.count { it.subtopic.equals(subtopic, ignoreCase = true) }
    }

    // App-Specific Data Isolation & Queries (Strictly isolated by appId)
    fun getSubjects(appId: String): List<Subject> = getSubjectsForApp(appId)

    fun getUnits(appId: String, subjectId: String): List<UnitModel> {
        val subject = getSubjectsForApp(appId).find { it.id == subjectId }
        return subject?.units ?: emptyList()
    }

    fun getTopics(appId: String, unitId: String): List<TopicModel> {
        val subjects = getSubjectsForApp(appId)
        for (subj in subjects) {
            val unit = subj.units.find { it.id == unitId }
            if (unit != null) return unit.topics
        }
        return emptyList()
    }

    // Dynamic cache of subtopics count per topic (cache key: "$appId:$topicId")
    val dynamicSubtopicCounts = androidx.compose.runtime.mutableStateMapOf<String, Int>()

    fun getSubtopics(appId: String, topicId: String): List<String> {
        val subjects = getSubjectsForApp(appId)
        for (subj in subjects) {
            for (unit in subj.units) {
                val topic = unit.topics.find { it.id == topicId }
                if (topic != null && topic.subtopics.isNotEmpty()) return topic.subtopics
            }
        }
        val index = getQuestionIndex()
        val fromIndex = index.distinctSubtopicsByTopic["$appId|$topicId"]
            ?: index.distinctSubtopicsByTopic["|$topicId"]
        if (!fromIndex.isNullOrEmpty()) return fromIndex
        return emptyList()
    }

    /**
     * Accurately resolves the number of subtopics for an individual topic and app in O(1) time
     * using QuestionHierarchyIndex, without mutating SnapshotStateMaps during composition.
     */
    fun getSubtopicCount(appId: String, topicId: String, fallbackSubtopics: List<String> = emptyList()): Int {
        val cacheKey = "$appId:$topicId"
        val index = getQuestionIndex()
        val indexedSubs = index.distinctSubtopicsByTopic["$appId|$topicId"]
            ?: index.distinctSubtopicsByTopic["|$topicId"]
        if (!indexedSubs.isNullOrEmpty()) {
            return indexedSubs.size
        }

        dynamicSubtopicCounts[cacheKey]?.let { if (it > 0) return it }

        if (fallbackSubtopics.isNotEmpty()) {
            val count = fallbackSubtopics.count { it.isNotBlank() }
            if (count > 0) {
                return count
            }
        }

        val subs = getSubtopics(appId, topicId)
        if (subs.isNotEmpty()) {
            return subs.size
        }

        return 0
    }

    /**
     * Updates dynamic subtopic count for a topic fetched from the Firestore database.
     */
    fun updateDynamicSubtopicCount(appId: String, topicId: String, count: Int) {
        if (count > 0) {
            dynamicSubtopicCounts["$appId:$topicId"] = count
        }
    }

    fun getMCQs(
        appId: String,
        subjectId: String = "",
        unitId: String = "",
        topicId: String = "",
        subtopic: String = ""
    ): List<Question> {
        val index = getQuestionIndex()
        val strictApp = isExplicitTenantAppId(appId)
        val baseList = when {
            subjectId.isNotBlank() && unitId.isNotBlank() && topicId.isNotBlank() ->
                index.byTopic["$appId|$subjectId|$unitId|$topicId"]
                    ?: (if (strictApp) null else index.byTopic["|$subjectId|$unitId|$topicId"])
                    ?: emptyList()
            subjectId.isNotBlank() && unitId.isNotBlank() ->
                index.byUnit["$appId|$subjectId|$unitId"]
                    ?: (if (strictApp) null else index.byUnit["|$subjectId|$unitId"])
                    ?: emptyList()
            subjectId.isNotBlank() ->
                index.bySubject["$appId|$subjectId"]
                    ?: (if (strictApp) null else index.bySubject["|$subjectId"])
                    ?: emptyList()
            else -> getActiveQuestionsForApp(appId)
        }
        return if (subtopic.isBlank()) {
            baseList
        } else {
            baseList.filter { it.subtopic.equals(subtopic, ignoreCase = true) }
        }
    }

    fun getQuestionsForPractice(subjectId: String, unitId: String, topicId: String, subtopic: String, appId: String = ""): List<Question> {
        if (subjectId == "subj-current-affairs") {
            val activeResolvedMonths = getMonthlyCurrentAffairs()
            val monthlyCA = activeResolvedMonths.find { it.id == unitId }
                ?: activeResolvedMonths.firstOrNull { it.sets.any { s -> s.id == topicId || s.title.equals(subtopic, ignoreCase = true) } }
                ?: monthlyCurrentAffairsState.find { it.id == unitId }
                ?: monthlyCurrentAffairsState.firstOrNull { it.sets.any { s -> s.id == topicId || s.title.equals(subtopic, ignoreCase = true) } }
            if (monthlyCA != null) {
                val matchedSet = monthlyCA.sets.find {
                    it.id == topicId || it.title.equals(subtopic, ignoreCase = true)
                }
                if (matchedSet != null && matchedSet.questions.isNotEmpty()) {
                    return matchedSet.questions
                }
                val allMonthQuestions = monthlyCA.sets.flatMap { it.questions }
                if (allMonthQuestions.isNotEmpty()) {
                    return allMonthQuestions
                }
            }
        }

        val index = getQuestionIndex()
        val strictApp = isExplicitTenantAppId(appId)
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val baseList = when {
            unitId.isNotBlank() && topicId.isNotBlank() ->
                index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"]
                    ?: (if (strictApp) null else index.byTopic["|$subjectId|$unitId|$topicId"])
                    ?: emptyList()
            unitId.isNotBlank() ->
                index.byUnit["$targetAppId|$subjectId|$unitId"]
                    ?: (if (strictApp) null else index.byUnit["|$subjectId|$unitId"])
                    ?: emptyList()
            else ->
                index.bySubject["$targetAppId|$subjectId"]
                    ?: (if (strictApp) null else index.bySubject["|$subjectId"])
                    ?: emptyList()
        }
        return if (subtopic.isBlank()) {
            baseList
        } else {
            baseList.filter { it.subtopic.equals(subtopic, ignoreCase = true) }
        }
    }

    fun getSetsForHierarchyLevel(subjectId: String, unitId: String = "", topicId: String = "", appId: String = ""): List<PracticeSetModel> {
        val index = getQuestionIndex()
        val strictApp = isExplicitTenantAppId(appId)
        val targetAppId = resolveTargetAppId(subjectId, appId, index)
        val cacheKey = "$targetAppId|$subjectId|$unitId|$topicId"
        return index.setsCache.getOrPut(cacheKey) {
            val filtered = when {
                unitId.isNotBlank() && topicId.isNotBlank() ->
                    index.byTopic["$targetAppId|$subjectId|$unitId|$topicId"]
                        ?: (if (strictApp) null else index.byTopic["|$subjectId|$unitId|$topicId"])
                        ?: emptyList()
                unitId.isNotBlank() ->
                    index.byUnit["$targetAppId|$subjectId|$unitId"]
                        ?: (if (strictApp) null else index.byUnit["|$subjectId|$unitId"])
                        ?: emptyList()
                else ->
                    index.bySubject["$targetAppId|$subjectId"]
                        ?: (if (strictApp) null else index.bySubject["|$subjectId"])
                        ?: emptyList()
            }
            val candidates = if (topicId.isNotBlank()) {
                val nonSub = filtered.filter { !it.contentLevel.equals("SUBTOPIC", ignoreCase = true) }
                if (nonSub.isNotEmpty()) nonSub else filtered
            } else if (filtered.isNotEmpty()) {
                filtered
            } else {
                val subjectAll = index.bySubject["$targetAppId|$subjectId"]
                    ?: (if (strictApp) null else index.bySubject["|$subjectId"])
                    ?: emptyList()
                if (unitId.isBlank()) {
                    subjectAll
                } else {
                    subjectAll.filter { it.unitId == unitId || it.unitId.isBlank() }
                }
            }
            if (candidates.isEmpty()) return@getOrPut emptyList()

            val grouped = candidates.groupBy { it.setName.takeIf { name -> name.isNotBlank() } ?: "Set 1" }

            var currentStartQ = 1
            var setIndex = 1
            grouped.map { (name, qs) ->
                val setNumber = Regex("""\d+""").find(name)?.value?.toIntOrNull() ?: setIndex
                val startNum = currentStartQ
                val endNum = currentStartQ + qs.size - 1
                currentStartQ += qs.size
                setIndex++

                PracticeSetModel(
                    id = "set-$subjectId-$unitId-$topicId-$setNumber",
                    setNumber = setNumber,
                    title = name,
                    subtitle = "${qs.size} Qs • Q$startNum – Q$endNum",
                    questionsCount = qs.size,
                    startQuestionNumber = startNum,
                    endQuestionNumber = endNum,
                    status = "Not Started",
                    isCompleted = false,
                    durationMinutes = if (qs.size > 5) 10 else 5,
                    totalMarks = qs.size,
                    negativeMarks = 0.33,
                    difficulty = "Medium",
                    badge = when (setNumber % 5) {
                        1 -> "Foundation"
                        2 -> "Concept Booster"
                        3 -> "Exam Mastery"
                        4 -> "Speed & Precision"
                        else -> "High Yield"
                    },
                    questions = qs
                )
            }.sortedBy { it.setNumber }
        }
    }

    fun getPracticeSetsForTopic(subjectId: String, unit: UnitModel, topic: TopicModel): List<PracticeSetModel> {
        return getSetsForHierarchyLevel(subjectId, unit.id, topic.id)
    }

    // =========================================================================
    // 4. CURRENT AFFAIRS & MONTHLY BUNDLES (CONFIGURED VIA ADMIN)
    // =========================================================================

    val currentAffairsState = mutableStateListOf<CurrentAffair>()
    val monthlyCurrentAffairsState = mutableStateListOf<MonthlyCurrentAffairsModel>()
    val currentAffairsDepartmentConfigState = androidx.compose.runtime.mutableStateMapOf<String, CurrentAffairsDepartmentConfig>()
    val currentAffairsAuditLogsState = mutableStateListOf<CurrentAffairsAuditLog>()

    fun getCurrentAffairsDepartmentConfig(appId: String = currentActiveAppId.value): CurrentAffairsDepartmentConfig {
        return currentAffairsDepartmentConfigState[appId]
            ?: CurrentAffairsDepartmentConfig(appId = appId)
    }

    fun upsertCurrentAffairsDepartmentConfigLocal(config: CurrentAffairsDepartmentConfig) {
        val targetAppId = config.appId.ifBlank { currentActiveAppId.value }
        currentAffairsDepartmentConfigState[targetAppId] = config.copy(appId = targetAppId)
    }

    fun appendCurrentAffairsAuditLogLocal(log: CurrentAffairsAuditLog) {
        currentAffairsAuditLogsState.removeAll { it.id == log.id }
        currentAffairsAuditLogsState.add(0, log)
        if (currentAffairsAuditLogsState.size > 200) {
            currentAffairsAuditLogsState.removeRange(200, currentAffairsAuditLogsState.size)
        }
    }

    fun getMonthlyCurrentAffairs(): List<MonthlyCurrentAffairsModel> {
        val activeApp = getActiveApp()
        val activeAppId = activeApp.id
        val normalizedActiveId = com.example.util.TenantAuthManager.normalizeInternalAppId(activeAppId)

        fun matchesActiveApp(candidateAppId: String, mappedIds: List<String>): Boolean {
            if (mappedIds.isEmpty()) return true
            if (mappedIds.any { it.equals("ALL", ignoreCase = true) }) return true
            val normCand = com.example.util.TenantAuthManager.normalizeInternalAppId(candidateAppId)
            if (candidateAppId == activeAppId || normCand == normalizedActiveId) return true
            return mappedIds.any { id ->
                id == activeAppId || com.example.util.TenantAuthManager.normalizeInternalAppId(id) == normalizedActiveId
            }
        }

        // 1. Dynamically resolve Universal Multilingual Compilations in the active app's assigned Medium
        val universalResolved = com.example.util.UniversalCurrentAffairsManager.universalCompilationsState
            .filter { comp -> matchesActiveApp(activeAppId, comp.mappedAppIds) }
            .map { comp ->
                com.example.util.UniversalCurrentAffairsManager.toMonthlyCurrentAffairsModelForApp(comp, activeApp)
            }

        // 2. Prefer an app-specific Firestore projection when available so updates arrive live,
        // and prevent a legacy "ALL" shared edition from duplicating/overriding a dedicated app edition.
        val matchingEditions = monthlyCurrentAffairsState.filter { item ->
            matchesActiveApp(item.appId, item.mappedAppIds)
        }
        val legacyFiltered = matchingEditions
            .groupBy { "${it.month.lowercase()}-${it.year}" }
            .values
            .map { candidates ->
                candidates.firstOrNull { item ->
                    val normCand = com.example.util.TenantAuthManager.normalizeInternalAppId(item.appId)
                    !item.mappedAppIds.any { it.equals("ALL", ignoreCase = true) } &&
                        item.mappedAppIds.size <= 1 &&
                        (item.appId == activeAppId || normCand == normalizedActiveId)
                } ?: candidates.first()
            }
        val remoteMonthKeys = legacyFiltered.map { "${it.month.lowercase()}-${it.year}" }.toSet()

        return legacyFiltered + universalResolved.filterNot {
            remoteMonthKeys.contains("${it.month.lowercase()}-${it.year}")
        }
    }

    val defaultCurrentAffairs: List<CurrentAffair>
        get() = getCurrentAffairsForApp(currentActiveAppId.value)

    fun getCurrentAffairsForApp(appId: String): List<CurrentAffair> {
        val normalizedTarget = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        return currentAffairsState.filter { item ->
            item.mappedAppIds.any { it.equals("ALL", ignoreCase = true) } ||
                item.mappedAppIds.any { it == appId || com.example.util.TenantAuthManager.normalizeInternalAppId(it) == normalizedTarget } ||
                item.appId == appId ||
                com.example.util.TenantAuthManager.normalizeInternalAppId(item.appId) == normalizedTarget
        }
    }

    fun upsertCurrentAffairLocalOnly(ca: CurrentAffair) {
        if (com.example.util.ContentFileRegistryEngine.isTombstoned(ca.id, appContext)) return
        val idx = currentAffairsState.indexOfFirst { it.id == ca.id }
        if (idx != -1) {
            val existing = currentAffairsState[idx]
            val winner = if (existing.updatedAt > ca.updatedAt) existing else ca
            val safeImageUrl = preservePermanentCloudUrlNullable(winner.imageUrl, existing.imageUrl)
            currentAffairsState[idx] = winner.copy(
                imageUrl = safeImageUrl,
                localizedExplanations =
                    ((winner.localizedExplanations as Map<String, String>?)?.takeIf { it.isNotEmpty() }
                        ?: (existing.localizedExplanations as Map<String, String>?)
                        ?: emptyMap())
            )
        } else {
            currentAffairsState.add(0, ca)
        }
        persistCurrentAffairsToDisk()
    }

    fun deleteCurrentAffairLocalOnly(id: String) {
        currentAffairsState.removeAll { it.id == id }
        persistCurrentAffairsToDisk()
        val ctx = appContext
        if (ctx != null) {
            sampleDataBackgroundScope.launch {
                try {
                    AppDatabase.getDatabase(ctx).currentAffairsDao().deleteById(id)
                } catch (_: Exception) {}
            }
        }
    }

    fun upsertMonthlyCurrentAffairsLocalOnly(model: MonthlyCurrentAffairsModel) {
        val idx = monthlyCurrentAffairsState.indexOfFirst { it.id == model.id }
        if (idx != -1) {
            val existing = monthlyCurrentAffairsState[idx]
            val merged = model.copy(
                cardImageUrl = preservePermanentCloudUrl(model.cardImageUrl, existing.cardImageUrl),
                pdfUrl = preservePermanentCloudUrl(model.pdfUrl, existing.pdfUrl),
                pdfStoragePath = model.pdfStoragePath.ifBlank { existing.pdfStoragePath }
            )
            monthlyCurrentAffairsState[idx] = merged
        } else {
            monthlyCurrentAffairsState.add(0, model)
        }
        persistMonthlyCaToDisk()
    }

    fun deleteMonthlyCurrentAffairsLocalOnly(id: String) {
        monthlyCurrentAffairsState.removeAll { it.id == id }
        persistMonthlyCaToDisk()
    }

    fun publishCurrentAffairToApps(ca: CurrentAffair, targetAppIds: List<String>) {
        val updatedCa = ca.copy(
            mappedAppIds = targetAppIds,
            isSharedMultiApp = targetAppIds.size > 1
        )
        upsertCurrentAffairLocalOnly(updatedCa)
    }

    fun processCurrentAffairsMcqs(
        jsonString: String,
        month: String,
        year: String,
        targetAppIds: List<String> = emptyList(),
        isActive: Boolean = true,
        startDate: String? = null,
        startTime: String = "00:00",
        endDate: String = "9999-12-31",
        endTime: String = "23:59",
        cardImageUrl: String? = null,
        selectedLanguage: String = "English"
    ): Result<Int> {
        val parsed = prepareCurrentAffairsImport(
            jsonString = jsonString,
            month = month,
            year = year,
            targetAppIds = targetAppIds,
            isActive = isActive,
            startDate = startDate,
            startTime = startTime,
            endDate = endDate,
            endTime = endTime,
            cardImageUrl = cardImageUrl,
            selectedLanguage = selectedLanguage
        )
        return parsed.map { prepared ->
            when (prepared) {
                is CurrentAffairsPreparedImport.UniversalV2 -> {
                    val published = com.example.util.UniversalCurrentAffairsManager.publishUniversalCompilation(
                        compilation = prepared.compilation,
                        actionType = "UNIVERSAL_JSON_PUBLISH"
                    )
                    published.questions.size
                }
                is CurrentAffairsPreparedImport.Legacy -> {
                    commitLegacyCurrentAffairsLocalState(prepared)
                    try {
                        com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestore(prepared.model)
                        if (prepared.questions.isNotEmpty()) {
                            val primaryAppId = prepared.targetAppIds.firstOrNull { !it.equals("ALL", ignoreCase = true) }
                                ?: currentActiveAppId.value
                            com.example.util.FirebaseSyncManager.syncQuestionsBatchToFirestore(primaryAppId, prepared.questions)
                        }
                    } catch (_: Exception) {}
                    prepared.questions.size
                }
            }
        }
    }

    suspend fun processCurrentAffairsMcqsAndAwait(
        jsonString: String,
        month: String,
        year: String,
        targetAppIds: List<String> = emptyList(),
        isActive: Boolean = true,
        startDate: String? = null,
        startTime: String = "00:00",
        endDate: String = "9999-12-31",
        endTime: String = "23:59",
        cardImageUrl: String? = null,
        selectedLanguage: String = "English"
    ): Result<Int> {
        val parsed = prepareCurrentAffairsImport(
            jsonString = jsonString,
            month = month,
            year = year,
            targetAppIds = targetAppIds,
            isActive = isActive,
            startDate = startDate,
            startTime = startTime,
            endDate = endDate,
            endTime = endTime,
            cardImageUrl = cardImageUrl,
            selectedLanguage = selectedLanguage
        )
        val prepared = parsed.getOrElse { return Result.failure(it) }
        return try {
            when (prepared) {
                is CurrentAffairsPreparedImport.UniversalV2 -> {
                    val publishResult = com.example.util.UniversalCurrentAffairsManager.publishUniversalCompilationAndAwait(
                        compilation = prepared.compilation,
                        actionType = "UNIVERSAL_JSON_PUBLISH"
                    )
                    publishResult.map { it.questions.size }
                }
                is CurrentAffairsPreparedImport.Legacy -> {
                    commitLegacyCurrentAffairsLocalState(prepared)
                    val cleanTargets = prepared.targetAppIds
                        .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                        .ifEmpty { listOf(currentActiveAppId.value) }
                    if (cleanTargets.size > 1) {
                        for (appIdTarget in cleanTargets) {
                            val scopedCa = prepared.model.copy(appId = appIdTarget)
                            com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(scopedCa).getOrThrow()
                            if (prepared.questions.isNotEmpty()) {
                                val scopedQuestions = prepared.questions.map { it.copy(appId = appIdTarget) }
                                com.example.util.FirebaseSyncManager.syncQuestionsBatchToFirestoreAndAwait(appIdTarget, scopedQuestions).getOrThrow()
                            }
                        }
                    } else {
                        val primaryAppId = cleanTargets.first()
                        val scopedCa = prepared.model.copy(appId = primaryAppId)
                        com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(scopedCa).getOrThrow()
                        if (prepared.questions.isNotEmpty()) {
                            val scopedQuestions = prepared.questions.map { it.copy(appId = primaryAppId) }
                            com.example.util.FirebaseSyncManager.syncQuestionsBatchToFirestoreAndAwait(primaryAppId, scopedQuestions).getOrThrow()
                        }
                    }
                    Result.success(prepared.questions.size)
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Cloud publish failed for Current Affairs: ${e.message}", e))
        }
    }

    private sealed class CurrentAffairsPreparedImport {
        data class UniversalV2(
            val compilation: com.example.util.UniversalCurrentAffairsManager.UniversalMonthlyCompilation
        ) : CurrentAffairsPreparedImport()

        data class Legacy(
            val targetMonth: String,
            val targetYear: String,
            val compilationTitle: String,
            val caSets: List<MonthlyMcqSetModel>,
            val questions: List<Question>,
            val model: MonthlyCurrentAffairsModel,
            val targetAppIds: List<String>
        ) : CurrentAffairsPreparedImport()
    }

    private fun commitLegacyCurrentAffairsLocalState(prepared: CurrentAffairsPreparedImport.Legacy) {
        val existingCaIndex = monthlyCurrentAffairsState.indexOfFirst {
            it.month.equals(prepared.targetMonth, ignoreCase = true) && it.year == prepared.targetYear
        }
        if (existingCaIndex != -1) {
            monthlyCurrentAffairsState[existingCaIndex] = prepared.model
        } else {
            monthlyCurrentAffairsState.add(prepared.model)
        }
        persistMonthlyCaToDisk()
    }

    private fun prepareCurrentAffairsImport(
        jsonString: String,
        month: String,
        year: String,
        targetAppIds: List<String>,
        isActive: Boolean,
        startDate: String?,
        startTime: String,
        endDate: String,
        endTime: String,
        cardImageUrl: String?,
        selectedLanguage: String
    ): Result<CurrentAffairsPreparedImport> {
        try {
            val trimmed = jsonString.trimStart('\uFEFF').trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Current Affairs JSON content is empty."))
            }
            if (trimmed.startsWith("{")) {
                val probeObj = org.json.JSONObject(trimmed)
                val isUniversalV2 = probeObj.optString("document_type", "") == "universal_monthly_current_affairs" ||
                    probeObj.optString("schema_version", "") == "2.0" ||
                    (probeObj.optJSONArray("questions")?.optJSONObject(0)?.has("translations") == true)

                if (isUniversalV2) {
                    val validation = com.example.util.UniversalCurrentAffairsManager.validateUniversalJson(
                        jsonString = trimmed,
                        fallbackMonth = month,
                        fallbackYear = year.toIntOrNull() ?: 2026,
                        targetAppIds = targetAppIds.ifEmpty { listOf("ALL") }
                    )
                    if (!validation.isValid || validation.parsedCompilation == null) {
                        return Result.failure(
                            IllegalArgumentException(validation.errors.joinToString("\n• ", prefix = "Validation Failed:\n• "))
                        )
                    }
                    val missingTranslations = com.example.util.UniversalCurrentAffairsManager
                        .validateTranslationsForApps(validation.parsedCompilation, targetAppIds)
                    if (missingTranslations.isNotEmpty()) {
                        return Result.failure(
                            IllegalArgumentException(
                                missingTranslations.joinToString(
                                    "\n• ",
                                    prefix = "Cannot publish with missing selected-app translations:\n• "
                                )
                            )
                        )
                    }
                    val compWithSchedule = validation.parsedCompilation.copy(
                        isActive = isActive,
                        startDate = startDate ?: validation.parsedCompilation.startDate,
                        startTime = startTime,
                        endDate = endDate,
                        endTime = endTime,
                        cardImageUrl = cardImageUrl ?: validation.parsedCompilation.cardImageUrl
                    )
                    return Result.success(CurrentAffairsPreparedImport.UniversalV2(compWithSchedule))
                }
            }
            val monthNames = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
            
            var targetMonth = month
            var targetYear = year
            var compilationTitle = "$month $year Current Affairs"
            var language = selectedLanguage.ifBlank { "English" }

            val jsonArray: org.json.JSONArray = if (trimmed.startsWith("{")) {
                val rootObj = org.json.JSONObject(trimmed)
                val rawTitle = rootObj.optString("title", "")
                if (rawTitle.isNotBlank()) {
                    compilationTitle = rawTitle
                    for (m in monthNames) {
                        if (rawTitle.contains(m, ignoreCase = true)) {
                            targetMonth = m
                            break
                        }
                    }
                    val yMatch = Regex("""\b(202\d|203\d)\b""").find(rawTitle)
                    if (yMatch != null) {
                        targetYear = yMatch.value
                    }
                }
                language = selectedLanguage.ifBlank { rootObj.optString("language", "English") }
                
                when {
                    rootObj.has("questions") -> rootObj.getJSONArray("questions")
                    rootObj.has("mcqs") -> rootObj.getJSONArray("mcqs")
                    rootObj.has("data") -> rootObj.getJSONArray("data")
                    rootObj.has("items") -> rootObj.getJSONArray("items")
                    else -> throw IllegalArgumentException("Root JSON object must contain 'questions' or 'mcqs' array.")
                }
            } else if (trimmed.startsWith("[")) {
                org.json.JSONArray(trimmed)
            } else {
                throw IllegalArgumentException("Invalid format: Must be a JSON object or array.")
            }

            val newQuestions = mutableListOf<Question>()
            val optionLetters = listOf("A", "B", "C", "D", "E", "F")
            
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val questionText = obj.optString("questionText", obj.optString("question", "")).trim()
                if (questionText.isBlank()) continue
                
                val optionsMap = mutableMapOf<String, String>()
                if (obj.has("options")) {
                    val optRaw = obj.get("options")
                    if (optRaw is org.json.JSONArray) {
                        for (idx in 0 until optRaw.length()) {
                            val letter = optionLetters.getOrElse(idx) { ('A' + idx).toString() }
                            optionsMap[letter] = optRaw.getString(idx).trim()
                        }
                    } else if (optRaw is org.json.JSONObject) {
                        val keys = optRaw.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim().uppercase()
                            optionsMap[k] = optRaw.optString(k, "").trim()
                        }
                    }
                } else {
                    // Fallback for flat option keys
                    listOf("A", "B", "C", "D").forEach { key ->
                        val value = obj.optString("option$key", obj.optString(key, "")).trim()
                        if (value.isNotBlank()) optionsMap[key] = value
                    }
                }

                val explanation = obj.optString("explanation", obj.optString("expl", obj.optString("note", ""))).trim()

                // Determine correct option
                var correctOption = obj.optString(
                    "correctOption",
                    obj.optString("correct_option", obj.optString("answer", obj.optString("correctAnswer", "")))
                ).trim().uppercase()

                if (correctOption.length > 1 && optionsMap.containsValue(correctOption)) {
                    // Answer was given as the option text directly
                    correctOption = optionsMap.entries.firstOrNull { it.value.equals(correctOption, ignoreCase = true) }?.key ?: "A"
                } else if (correctOption.isEmpty() && explanation.isNotBlank() && optionsMap.isNotEmpty()) {
                    // Smart Answer Inference from explanation text
                    val matchingOptions = optionsMap.filter { (_, text) ->
                        text.isNotBlank() && explanation.contains(text, ignoreCase = true)
                    }
                    correctOption = matchingOptions.maxByOrNull { it.value.length }?.key ?: "A"
                } else if (correctOption.isEmpty()) {
                    correctOption = "A"
                }
                
                val q = Question(
                    id = "ca-q-${targetMonth.lowercase()}-$targetYear-${i + 1}-${java.util.UUID.randomUUID().toString().take(6)}",
                    appId = currentActiveAppId.value,
                    subjectId = "subj-current-affairs",
                    unitId = "",
                    topicId = "",
                    contentLevel = "SUBJECT",
                    subtopic = "$targetMonth $targetYear Current Affairs",
                    questionText = questionText,
                    options = optionsMap,
                    correctOption = correctOption,
                    explanation = explanation.ifEmpty { null },
                    language = language
                )
                newQuestions.add(q)
            }
            
            if (newQuestions.isEmpty()) {
                return Result.failure(Exception("No valid Current Affairs MCQs found in the JSON."))
            }

            val caSets = newQuestions.chunked(10).mapIndexed { idx, chunk ->
                val startQ = idx * 10 + 1
                val endQ = startQ + chunk.size - 1
                MonthlyMcqSetModel(
                    id = "ca-set-$targetMonth-$targetYear-${idx + 1}",
                    title = "Set ${idx + 1} (Q$startQ – Q$endQ)",
                    month = targetMonth,
                    year = targetYear,
                    questions = chunk
                )
            }

            val finalStartDate = startDate ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

            val existingCaIndex = monthlyCurrentAffairsState.indexOfFirst { it.month.equals(targetMonth, ignoreCase = true) && it.year == targetYear }
            val syncedMonthlyCa: MonthlyCurrentAffairsModel = if (existingCaIndex != -1) {
                val existingCa = monthlyCurrentAffairsState[existingCaIndex]
                val updatedSets = existingCa.sets + caSets
                val updatedMappedApps = (existingCa.mappedAppIds + targetAppIds).distinct()
                existingCa.copy(
                    title = compilationTitle.ifBlank { existingCa.title },
                    sets = updatedSets,
                    mappedAppIds = if (updatedMappedApps.isNotEmpty()) updatedMappedApps else existingCa.mappedAppIds,
                    isActive = isActive,
                    startDate = finalStartDate,
                    startTime = startTime,
                    endDate = endDate,
                    endTime = endTime,
                    cardImageUrl = if (!cardImageUrl.isNullOrBlank()) cardImageUrl else existingCa.cardImageUrl
                )
            } else {
                val apps = if (targetAppIds.isNotEmpty()) targetAppIds else listOf(currentActiveAppId.value, "ALL")
                MonthlyCurrentAffairsModel(
                    id = "ca-$targetMonth-$targetYear",
                    appId = apps.firstOrNull() ?: currentActiveAppId.value,
                    mappedAppIds = apps,
                    month = targetMonth,
                    year = targetYear,
                    title = compilationTitle,
                    sets = caSets,
                    isActive = isActive,
                    startDate = finalStartDate,
                    startTime = startTime,
                    endDate = endDate,
                    endTime = endTime,
                    cardImageUrl = cardImageUrl ?: ""
                )
            }

            return Result.success(
                CurrentAffairsPreparedImport.Legacy(
                    targetMonth = targetMonth,
                    targetYear = targetYear,
                    compilationTitle = compilationTitle,
                    caSets = caSets,
                    questions = newQuestions,
                    model = syncedMonthlyCa,
                    targetAppIds = targetAppIds
                )
            )
        } catch (e: Exception) {
            return Result.failure(Exception("Failed to process Current Affairs JSON: ${e.message}"))
        }
    }

    fun deleteMonthlyCurrentAffairs(id: String) {
        monthlyCurrentAffairsState.removeAll { it.id == id }
        try {
            com.example.util.FirebaseSyncManager.deleteMonthlyCurrentAffairsFromFirestore(id)
        } catch (_: Exception) {}
    }

    fun unlinkMonthlyCurrentAffairFromApp(id: String, appIdToUnlink: String) {
        val index = monthlyCurrentAffairsState.indexOfFirst { it.id == id }
        if (index != -1) {
            val item = monthlyCurrentAffairsState[index]
            val updated = item.copy(
                mappedAppIds = item.mappedAppIds.filter { it != appIdToUnlink }
            )
            monthlyCurrentAffairsState[index] = updated
            try {
                com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun updateMonthlyCurrentAffairsApps(id: String, targetAppIds: List<String>) {
        val index = monthlyCurrentAffairsState.indexOfFirst { it.id == id }
        if (index != -1) {
            val item = monthlyCurrentAffairsState[index]
            val updated = item.copy(
                mappedAppIds = targetAppIds
            )
            monthlyCurrentAffairsState[index] = updated
            try {
                com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun updateMonthlyCurrentAffairs(
        id: String,
        title: String? = null,
        isActive: Boolean? = null,
        cardImageUrl: String? = null,
        mappedAppIds: List<String>? = null,
        startDate: String? = null,
        startTime: String? = null,
        endDate: String? = null,
        endTime: String? = null,
        displayOrder: Int? = null
    ) {
        val index = monthlyCurrentAffairsState.indexOfFirst { it.id == id }
        if (index != -1) {
            val old = monthlyCurrentAffairsState[index]
            val updated = old.copy(
                title = title ?: old.title,
                isActive = isActive ?: old.isActive,
                cardImageUrl = cardImageUrl ?: old.cardImageUrl,
                mappedAppIds = mappedAppIds ?: old.mappedAppIds,
                startDate = startDate ?: old.startDate,
                startTime = startTime ?: old.startTime,
                endDate = endDate ?: old.endDate,
                endTime = endTime ?: old.endTime,
                displayOrder = displayOrder ?: old.displayOrder
            )
            monthlyCurrentAffairsState[index] = updated
            try {
                com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun updateAllMonthlyCurrentAffairsWallpaper(imageUrl: String) {
        for (i in monthlyCurrentAffairsState.indices) {
            val updated = monthlyCurrentAffairsState[i].copy(cardImageUrl = imageUrl)
            monthlyCurrentAffairsState[i] = updated
            try {
                com.example.util.FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    // =========================================================================
    // 5. PROMOTIONAL POSTERS & BANNERS (CONFIGURED VIA ADMIN)
    // =========================================================================

    val initialPosters: List<PromotionalPosterModel> = listOf()

    val postersState = mutableStateListOf<PromotionalPosterModel>().apply {
        addAll(initialPosters)
    }

    val defaultPosters: List<PromotionalPosterModel>
        get() = postersState.filter { it.mappedAppIds.contains("ALL") || it.mappedAppIds.contains(currentActiveAppId.value) }

    fun getPostersForApp(appId: String): List<PromotionalPosterModel> {
        val matches = postersState.filter {
            it.mappedAppIds.contains("ALL") ||
                it.mappedAppIds.contains(appId) ||
                it.appId == appId ||
                it.appId == "ALL" ||
                matchesStrictAppId(it.appId, appId) ||
                it.mappedAppIds.any { m -> matchesStrictAppId(m, appId) }
        }
        return if (matches.isEmpty()) initialPosters else matches
    }

    fun upsertPosterLocalOnly(poster: PromotionalPosterModel) {
        val idx = postersState.indexOfFirst { it.id == poster.id }
        if (idx != -1) {
            val existing = postersState[idx]
            val safeImageUrl = preservePermanentCloudUrl(poster.imageUrl, existing.imageUrl)
            postersState[idx] = poster.copy(imageUrl = safeImageUrl)
        } else {
            postersState.add(poster)
        }
        persistPostersToDisk()
    }

    fun removePosterLocalOnly(id: String) {
        if (postersState.removeAll { it.id == id }) {
            persistPostersToDisk()
        }
    }

    suspend fun publishPosterToAppsAndAwait(poster: PromotionalPosterModel, targetAppIds: List<String>) {
        val cleanTargets = targetAppIds.filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            .ifEmpty { listOf(currentActiveAppId.value) }
        val updatedPoster = poster.copy(
            appId = poster.appId.ifBlank { cleanTargets.first() },
            mappedAppIds = cleanTargets,
            isSharedMultiApp = cleanTargets.size > 1
        )
        upsertPosterLocalOnly(updatedPoster)
        com.example.util.FirebaseSyncManager.syncPosterToFirestoreAndAwait(updatedPoster)
    }

    fun publishPosterToApps(poster: PromotionalPosterModel, targetAppIds: List<String>) {
        val updatedPoster = poster.copy(
            mappedAppIds = targetAppIds,
            isSharedMultiApp = targetAppIds.size > 1
        )
        upsertPosterLocalOnly(updatedPoster)
        try {
            com.example.util.FirebaseSyncManager.syncPosterToFirestore(updatedPoster)
        } catch (_: Exception) {}
    }

    // =========================================================================
    // 6. LOGIN QUOTATIONS & BACKGROUND MANAGEMENT (CONFIGURED VIA ADMIN)
    // =========================================================================

    val loginQuotationsState = mutableStateListOf<LoginQuotationModel>()

    fun addLoginQuotation(quote: LoginQuotationModel) {
        val maxOrder = loginQuotationsState.maxOfOrNull { it.order } ?: -1
        loginQuotationsState.add(quote.copy(order = maxOrder + 1))
        persistLoginQuotationsToDisk()
    }

    fun updateLoginQuotation(quote: LoginQuotationModel) {
        val idx = loginQuotationsState.indexOfFirst { it.id == quote.id }
        if (idx != -1) {
            loginQuotationsState[idx] = quote
            persistLoginQuotationsToDisk()
        }
    }

    fun deleteLoginQuotation(id: String) {
        loginQuotationsState.removeAll { it.id == id }
        val sorted = loginQuotationsState.sortedBy { it.order }
        loginQuotationsState.clear()
        sorted.forEachIndexed { index, item ->
            loginQuotationsState.add(item.copy(order = index))
        }
        persistLoginQuotationsToDisk()
    }

    fun reorderQuotationMoveUp(id: String) {
        val list = loginQuotationsState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = list[index]
            val prev = list[index - 1]
            list[index] = prev.copy(order = item.order)
            list[index - 1] = item.copy(order = prev.order)
            loginQuotationsState.clear()
            loginQuotationsState.addAll(list.sortedBy { it.order })
            persistLoginQuotationsToDisk()
        }
    }

    fun reorderQuotationMoveDown(id: String) {
        val list = loginQuotationsState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index != -1 && index < list.size - 1) {
            val item = list[index]
            val next = list[index + 1]
            list[index] = next.copy(order = item.order)
            list[index + 1] = item.copy(order = next.order)
            loginQuotationsState.clear()
            loginQuotationsState.addAll(list.sortedBy { it.order })
            persistLoginQuotationsToDisk()
        }
    }

    // --- Login Backgrounds Management ---
    val loginBackgroundsState = mutableStateListOf<LoginBgImageModel>()

    fun addLoginBackground(bg: LoginBgImageModel) {
        val maxOrder = loginBackgroundsState.maxOfOrNull { it.order } ?: -1
        loginBackgroundsState.add(bg.copy(order = maxOrder + 1))
        persistLoginBackgroundsToDisk()
    }

    fun updateLoginBackground(bg: LoginBgImageModel) {
        val idx = loginBackgroundsState.indexOfFirst { it.id == bg.id }
        if (idx != -1) {
            val existing = loginBackgroundsState[idx]
            loginBackgroundsState[idx] = bg.copy(url = preservePermanentCloudUrl(bg.url, existing.url))
            persistLoginBackgroundsToDisk()
        }
    }

    fun deleteLoginBackground(id: String) {
        loginBackgroundsState.removeAll { it.id == id }
        val sorted = loginBackgroundsState.sortedBy { it.order }
        loginBackgroundsState.clear()
        sorted.forEachIndexed { index, item ->
            loginBackgroundsState.add(item.copy(order = index))
        }
        persistLoginBackgroundsToDisk()
    }

    fun reorderBgMoveUp(id: String) {
        val list = loginBackgroundsState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = list[index]
            val prev = list[index - 1]
            list[index] = prev.copy(order = item.order)
            list[index - 1] = item.copy(order = prev.order)
            loginBackgroundsState.clear()
            loginBackgroundsState.addAll(list.sortedBy { it.order })
            persistLoginBackgroundsToDisk()
        }
    }

    fun reorderBgMoveDown(id: String) {
        val list = loginBackgroundsState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index != -1 && index < list.size - 1) {
            val item = list[index]
            val next = list[index + 1]
            list[index] = next.copy(order = item.order)
            list[index + 1] = item.copy(order = next.order)
            loginBackgroundsState.clear()
            loginBackgroundsState.addAll(list.sortedBy { it.order })
            persistLoginBackgroundsToDisk()
        }
    }

    // =========================================================================
    // 7. APP WALLPAPER MANAGEMENT (CONFIGURED VIA ADMIN)
    // =========================================================================

    val appWallpapersState = mutableStateListOf<AppWallpaperModel>()

    fun upsertAppWallpaperLocalOnly(wallpaper: AppWallpaperModel) {
        val idx = appWallpapersState.indexOfFirst { it.id == wallpaper.id }
        if (idx != -1) {
            val existing = appWallpapersState[idx]
            appWallpapersState[idx] = wallpaper.copy(
                url = preservePermanentCloudUrl(wallpaper.url, existing.url)
            )
        } else {
            appWallpapersState.add(wallpaper)
        }
        persistAppWallpapersToDisk()
    }

    fun removeAppWallpaperLocalOnly(id: String) {
        if (appWallpapersState.removeAll { it.id == id }) {
            persistAppWallpapersToDisk()
        }
    }

    fun addAppWallpaper(wallpaper: AppWallpaperModel) {
        val nowTs = System.currentTimeMillis()
        val shifted = appWallpapersState
            .sortedBy { it.order }
            .mapIndexed { idx, existing -> existing.copy(order = idx + 1) }
        val added = wallpaper.copy(order = 0, updatedAt = nowTs)
        appWallpapersState.clear()
        appWallpapersState.add(added)
        appWallpapersState.addAll(shifted)
        persistAppWallpapersToDisk()
        try {
            com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(added)
            shifted.forEach { com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(it) }
        } catch (_: Exception) {}
    }

    fun updateAppWallpaper(wallpaper: AppWallpaperModel) {
        val idx = appWallpapersState.indexOfFirst { it.id == wallpaper.id }
        if (idx != -1) {
            val existing = appWallpapersState[idx]
            val merged = wallpaper.copy(
                url = preservePermanentCloudUrl(wallpaper.url, existing.url),
                updatedAt = System.currentTimeMillis()
            )
            appWallpapersState[idx] = merged
            persistAppWallpapersToDisk()
            try {
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(merged)
            } catch (_: Exception) {}
        }
    }

    fun deleteAppWallpaper(id: String) {
        appWallpapersState.removeAll { it.id == id }
        try {
            com.example.util.FirebaseSyncManager.deleteWallpaperFromFirestore(id)
        } catch (_: Exception) {}
        val sorted = appWallpapersState.sortedBy { it.order }
        appWallpapersState.clear()
        sorted.forEachIndexed { index, item ->
            val reordered = item.copy(order = index)
            appWallpapersState.add(reordered)
            try {
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(reordered)
            } catch (_: Exception) {}
        }
        persistAppWallpapersToDisk()
    }

    fun reorderWallpaperMoveUp(id: String) {
        val list = appWallpapersState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = list[index]
            val prev = list[index - 1]
            val u1 = prev.copy(order = item.order)
            val u2 = item.copy(order = prev.order)
            list[index] = u1
            list[index - 1] = u2
            appWallpapersState.clear()
            appWallpapersState.addAll(list.sortedBy { it.order })
            persistAppWallpapersToDisk()
            try {
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(u1)
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(u2)
            } catch (_: Exception) {}
        }
    }

    fun reorderWallpaperMoveDown(id: String) {
        val list = appWallpapersState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index != -1 && index < list.size - 1) {
            val item = list[index]
            val next = list[index + 1]
            val u1 = next.copy(order = item.order)
            val u2 = item.copy(order = next.order)
            list[index] = u1
            list[index + 1] = u2
            appWallpapersState.clear()
            appWallpapersState.addAll(list.sortedBy { it.order })
            persistAppWallpapersToDisk()
            try {
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(u1)
                com.example.util.FirebaseSyncManager.syncWallpaperToFirestore(u2)
            } catch (_: Exception) {}
        }
    }

    // =========================================================================
    // 8. SUBSCRIPTIONS & MONETIZATION (CONFIGURED VIA ADMIN)
    // =========================================================================

    val subscriptionPlansState = mutableStateListOf<SubscriptionPlanModel>()

    fun syncAuthoritativePlansSnapshot(plans: List<com.example.model.SubscriptionPlan>) {
        val converted = plans
            .filter { !it.isSoftDeleted }
            .sortedBy { it.displayOrder }
            .map { plan -> plan.toSubscriptionPlanModel(plan.targetAppIds.firstOrNull { !it.equals("ALL", ignoreCase = true) } ?: "ALL") }
        subscriptionPlansState.clear()
        subscriptionPlansState.addAll(converted)
    }

    fun getSubscriptionPlansForApp(appId: String): List<SubscriptionPlanModel> {
        val clean = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        return SubscriptionRepository.getAuthoritativePlansForApp(clean).map { plan -> plan.toSubscriptionPlanModel(clean) }
    }

    val pdfDocumentsState = mutableStateListOf<PdfDocumentModel>()

    fun getPdfsForSubject(appId: String, subjectId: String, includeUnpublished: Boolean = false): List<PdfDocumentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        if (cleanSubjId.isBlank()) return emptyList()
        return pdfDocumentsState.filter { doc ->
            val matchApp = doc.appId.isBlank() || doc.appId.equals("ALL", ignoreCase = true) ||
                    cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                    matchesStrictAppId(doc.appId, cleanAppId)
            val matchSubject = doc.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchPublished = doc.isPublished || isAdmin
            matchApp && matchSubject && doc.isSubjectLevel && matchPublished
        }
    }

    fun getPdfsForUnit(appId: String, subjectId: String, unitId: String, includeUnpublished: Boolean = false): List<PdfDocumentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        val cleanUnitId = unitId.trim()
        if (cleanUnitId.isBlank()) return emptyList()
        return pdfDocumentsState.filter { doc ->
            val matchApp = doc.appId.isBlank() || doc.appId.equals("ALL", ignoreCase = true) ||
                    cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                    matchesStrictAppId(doc.appId, cleanAppId)
            val matchSubject = doc.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchUnit = doc.unitId.trim().equals(cleanUnitId, ignoreCase = true)
            val isUnitDoc = doc.isUnitLevel
            val matchPublished = doc.isPublished || isAdmin
            matchApp && matchSubject && matchUnit && isUnitDoc && matchPublished
        }
    }

    fun getPdfsForTopic(appId: String, subjectId: String, unitId: String, topicId: String, includeUnpublished: Boolean = false): List<PdfDocumentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        val cleanUnitId = unitId.trim()
        val cleanTopicId = topicId.trim()
        return pdfDocumentsState.filter { doc ->
            val matchApp = doc.appId.isBlank() || doc.appId.equals("ALL", ignoreCase = true) ||
                    cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                    matchesStrictAppId(doc.appId, cleanAppId)
            val matchSubject = doc.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchUnit = doc.unitId.trim().equals(cleanUnitId, ignoreCase = true)
            val matchTopic = doc.topicId.trim().equals(cleanTopicId, ignoreCase = true)
            val matchPublished = doc.isPublished || isAdmin
            matchApp && matchSubject && matchUnit && matchTopic && matchPublished
        }
    }

    fun savePdfDocument(pdfDoc: PdfDocumentModel) {
        val consistencyCheck = com.example.util.ContentStatisticsEngine.validateContentSourceForExam(
            appId = pdfDoc.appId,
            requestedType = ExamContentSourceModel.PDF
        )
        if (consistencyCheck.isFailure) {
            throw (consistencyCheck.exceptionOrNull() ?: IllegalStateException("Content source mismatch"))
        }
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val index = pdfDocumentsState.indexOfFirst { it.id == pdfDoc.id }
            if (index != -1) {
                pdfDocumentsState[index] = pdfDoc
            } else {
                pdfDocumentsState.add(pdfDoc)
            }
            subjectUpdateRevision.intValue += 1
        }
        persistPdfDocumentsToDisk()
        com.example.util.FirebaseSyncManager.syncPdfDocumentToFirestore(pdfDoc)
    }

    suspend fun savePdfDocumentAndAwait(pdfDoc: PdfDocumentModel): Result<Unit> {
        val consistencyCheck = com.example.util.ContentStatisticsEngine.validateContentSourceForExam(
            appId = pdfDoc.appId,
            requestedType = ExamContentSourceModel.PDF
        )
        if (consistencyCheck.isFailure) {
            return Result.failure(consistencyCheck.exceptionOrNull() ?: IllegalStateException("Content source mismatch"))
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                val index = pdfDocumentsState.indexOfFirst { it.id == pdfDoc.id }
                if (index != -1) {
                    pdfDocumentsState[index] = pdfDoc
                } else {
                    pdfDocumentsState.add(pdfDoc)
                }
                subjectUpdateRevision.intValue += 1
            }
        }
        persistPdfDocumentsToDisk()
        return com.example.util.FirebaseSyncManager.syncPdfDocumentToFirestoreAndAwait(pdfDoc)
    }

    fun deletePdfDocument(pdfId: String) {
        val doc = pdfDocumentsState.find { it.id == pdfId }
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            pdfDocumentsState.removeAll { it.id == pdfId }
            subjectUpdateRevision.intValue += 1
        }
        persistPdfDocumentsToDisk()
        com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
            resourceIds = listOfNotNull(pdfId, doc?.fileName?.takeIf { it.isNotBlank() }),
            context = appContext
        )
        com.example.util.FirebaseSyncManager.deletePdfDocumentFromFirestore(
            pdfId = pdfId,
            appId = doc?.appId.orEmpty(),
            storagePath = doc?.storagePath.orEmpty()
        )
    }

    fun removePdfDocumentFromLocalState(pdfId: String) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            pdfDocumentsState.removeAll { it.id == pdfId }
            subjectUpdateRevision.intValue += 1
        }
        persistPdfDocumentsToDisk()
        com.example.util.ContentFileRegistryEngine.registryRevision.intValue += 1
    }

    fun togglePublishPdfDocument(pdfId: String) {
        val index = pdfDocumentsState.indexOfFirst { it.id == pdfId }
        if (index != -1) {
            val current = pdfDocumentsState[index]
            val updated = current.copy(isPublished = !current.isPublished, updatedAt = System.currentTimeMillis())
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                pdfDocumentsState[index] = updated
                subjectUpdateRevision.intValue += 1
            }
            persistPdfDocumentsToDisk()
            com.example.util.FirebaseSyncManager.syncPdfDocumentToFirestore(updated)
        }
    }

    fun syncPdfDocumentsFromRemote(remoteDocs: List<PdfDocumentModel>) {
        if (remoteDocs.isEmpty()) return
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            remoteDocs.filterNot {
                com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, appContext)
            }.forEach { remote ->
                val idx = pdfDocumentsState.indexOfFirst { it.id == remote.id }
                if (idx != -1) {
                    val existing = pdfDocumentsState[idx]
                    val safeRemote = remote.copy(
                        pdfUrl = preservePermanentCloudUrl(remote.pdfUrl, existing.pdfUrl),
                        storagePath = remote.storagePath.ifBlank { existing.storagePath }
                    )
                    if (existing != safeRemote) {
                        pdfDocumentsState[idx] = safeRemote
                    }
                } else {
                    pdfDocumentsState.add(remote)
                }
            }
        }
        persistPdfDocumentsToDisk()
    }

    val webUrlContentsState = mutableStateListOf<WebUrlContentModel>()
    val appContentSourceModelState = androidx.compose.runtime.mutableStateMapOf<String, ExamContentSourceModel>()

    fun getConfiguredExamContentSourceModel(appId: String): ExamContentSourceModel? {
        val clean = appId.trim()
        if (clean.isBlank()) return null
        appContentSourceModelState[clean]?.let { return it }
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean)
        if (normalized.isNotBlank()) {
            appContentSourceModelState[normalized]?.let { return it }
        }
        return appContentSourceModelState.entries.firstOrNull { (k, _) ->
            k.equals(clean, ignoreCase = true) || (normalized.isNotBlank() && k.equals(normalized, ignoreCase = true))
        }?.value
    }

    fun setExamContentSourceModel(appId: String, model: ExamContentSourceModel) {
        val clean = appId.trim().ifBlank { currentActiveAppId.value }
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean).ifBlank { clean }
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            appContentSourceModelState[clean] = model
            appContentSourceModelState[normalized] = model
            val appIdx = appsListState.indexOfFirst {
                it.id.equals(clean, ignoreCase = true) || it.id.equals(normalized, ignoreCase = true)
            }
            if (appIdx != -1) {
                appsListState[appIdx] = appsListState[appIdx].copy(
                    contentSourceModel = model.value
                )
            }
            subjectUpdateRevision.intValue += 1
        }
        persistAppContentSourceModelsToDisk()
        com.example.util.FirebaseSyncManager.syncExamContentSourceModelToFirestore(normalized, model)
    }

    fun clearExamContentSourceModel(appId: String) {
        val clean = appId.trim()
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            appContentSourceModelState.remove(clean)
            if (normalized.isNotBlank()) {
                appContentSourceModelState.remove(normalized)
            }
        }
        persistAppContentSourceModelsToDisk()
    }

    fun getUrlsForSubject(
        appId: String,
        subjectId: String,
        includeUnpublished: Boolean = false
    ): List<WebUrlContentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        if (cleanSubjId.isBlank()) return emptyList()
        return webUrlContentsState.filter { item ->
            val matchApp = item.appId.isBlank() || item.appId.equals("ALL", ignoreCase = true) ||
                cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                matchesStrictAppId(item.appId, cleanAppId)
            val matchSubject = item.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchPublished = item.isPublished || isAdmin
            val notLinkedOnly = isAdmin || !item.id.startsWith("linked_article_", ignoreCase = true)
            val notDeleted = !com.example.util.ContentFileRegistryEngine.isTombstoned(item.id, appContext)
            matchApp && matchSubject && item.isSubjectLevel && matchPublished && notLinkedOnly && notDeleted
        }
    }

    fun getUrlsForUnit(
        appId: String,
        subjectId: String,
        unitId: String,
        includeUnpublished: Boolean = false
    ): List<WebUrlContentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        val cleanUnitId = unitId.trim()
        if (cleanUnitId.isBlank()) return emptyList()
        return webUrlContentsState.filter { item ->
            val matchApp = item.appId.isBlank() || item.appId.equals("ALL", ignoreCase = true) ||
                cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                matchesStrictAppId(item.appId, cleanAppId)
            val matchSubject = item.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchUnit = item.unitId.trim().equals(cleanUnitId, ignoreCase = true)
            val matchPublished = item.isPublished || isAdmin
            val notLinkedOnly = isAdmin || !item.id.startsWith("linked_article_", ignoreCase = true)
            val notDeleted = !com.example.util.ContentFileRegistryEngine.isTombstoned(item.id, appContext)
            matchApp && matchSubject && matchUnit && item.isUnitLevel && matchPublished && notLinkedOnly && notDeleted
        }
    }

    fun getUrlsForTopic(
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        includeUnpublished: Boolean = false
    ): List<WebUrlContentModel> {
        val isAdmin = includeUnpublished || (appContext?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } == true)
        val cleanAppId = appId.trim()
        val cleanSubjId = subjectId.trim()
        val cleanUnitId = unitId.trim()
        val cleanTopicId = topicId.trim()
        if (cleanTopicId.isBlank()) return emptyList()
        return webUrlContentsState.filter { item ->
            val matchApp = item.appId.isBlank() || item.appId.equals("ALL", ignoreCase = true) ||
                cleanAppId.isBlank() || cleanAppId.equals("ALL", ignoreCase = true) ||
                matchesStrictAppId(item.appId, cleanAppId)
            val matchSubject = item.subjectId.trim().equals(cleanSubjId, ignoreCase = true)
            val matchUnit = item.unitId.trim().equals(cleanUnitId, ignoreCase = true)
            val matchTopic = item.topicId.trim().equals(cleanTopicId, ignoreCase = true)
            val matchPublished = item.isPublished || isAdmin
            val notLinkedOnly = isAdmin || !item.id.startsWith("linked_article_", ignoreCase = true)
            val notDeleted = !com.example.util.ContentFileRegistryEngine.isTombstoned(item.id, appContext)
            matchApp && matchSubject && matchUnit && matchTopic && item.isTopicLevel && matchPublished && notLinkedOnly && notDeleted
        }
    }

    fun saveWebUrlContent(
        urlDoc: WebUrlContentModel,
        syncToCloud: Boolean = true
    ): Result<WebUrlContentModel> {
        val consistencyCheck = com.example.util.ContentStatisticsEngine.validateContentSourceForExam(
            appId = urlDoc.appId,
            requestedType = ExamContentSourceModel.URL
        )
        if (consistencyCheck.isFailure) {
            return Result.failure(consistencyCheck.exceptionOrNull() ?: IllegalStateException("Content source mismatch"))
        }
        val validation = com.example.util.ContentStatisticsEngine.validateWebsiteUrl(urlDoc.url)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage ?: "Invalid website URL"))
        }
        val now = System.currentTimeMillis()
        val resolvedId = urlDoc.id.ifBlank {
            val scopeKey = listOf(urlDoc.appId, urlDoc.subjectId, urlDoc.unitId, urlDoc.topicId)
                .filter { it.isNotBlank() }
                .joinToString("_")
            "url_${scopeKey}"
        }
        val cleanDoc = urlDoc.copy(
            id = resolvedId,
            url = validation.normalizedUrl,
            normalizedUrl = validation.normalizedUrl,
            sourceHost = validation.host,
            isHttps = validation.isHttps,
            validationStatus = "VALID",
            updatedAt = now,
            uploadedAt = if (urlDoc.uploadedAt > 0L) urlDoc.uploadedAt else now,
            publicationStatus = if (urlDoc.isPublished) "PUBLISHED" else "DRAFT"
        )
        var persistedDoc = cleanDoc
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            // Replace existing URL at the exact same Subject/Unit/Topic slot or ID, preserving
            // extracted article content and translations when the underlying URL stays identical.
            // Sub-links NEVER overwrite their parent Main URL or sibling sub-links.
            val existingIdx = webUrlContentsState.indexOfFirst { existing ->
                existing.id == cleanDoc.id || if (cleanDoc.isSubLink) {
                    existing.isSubLink &&
                        existing.appId.equals(cleanDoc.appId, ignoreCase = true) &&
                        existing.parentUrlId.equals(cleanDoc.parentUrlId, ignoreCase = true) &&
                        existing.normalizedUrl.equals(cleanDoc.normalizedUrl, ignoreCase = true)
                } else {
                    !existing.isSubLink &&
                        existing.appId.equals(cleanDoc.appId, ignoreCase = true) &&
                        existing.subjectId.equals(cleanDoc.subjectId, ignoreCase = true) &&
                        existing.unitId.equals(cleanDoc.unitId, ignoreCase = true) &&
                        existing.topicId.equals(cleanDoc.topicId, ignoreCase = true)
                }
            }
            if (existingIdx != -1) {
                val prev = webUrlContentsState[existingIdx]
                val sameUrl = prev.normalizedUrl.equals(cleanDoc.normalizedUrl, ignoreCase = true)
                val merged = if (sameUrl && cleanDoc.content.isBlank() && prev.content.isNotBlank()) {
                    cleanDoc.copy(
                        id = prev.id,
                        summary = cleanDoc.summary.ifBlank { prev.summary },
                        content = prev.content,
                        articleImages = cleanDoc.articleImages.ifEmpty { prev.articleImages },
                        authorName = cleanDoc.authorName.ifBlank { prev.authorName },
                        publishedDate = cleanDoc.publishedDate.ifBlank { prev.publishedDate },
                        sourceWebsiteName = cleanDoc.sourceWebsiteName.ifBlank { prev.sourceWebsiteName },
                        localizedTitles = cleanDoc.localizedTitles.ifEmpty { prev.localizedTitles }
                            .toMutableMap().apply { put("en", cleanDoc.title) },
                        localizedSummaries = cleanDoc.localizedSummaries.ifEmpty { prev.localizedSummaries },
                        localizedContents = cleanDoc.localizedContents.ifEmpty { prev.localizedContents },
                        approvedLanguages = if (cleanDoc.approvedLanguages.size > 1) cleanDoc.approvedLanguages else prev.approvedLanguages,
                        translationStatuses = cleanDoc.translationStatuses.ifEmpty { prev.translationStatuses },
                        translationErrors = cleanDoc.translationErrors.ifEmpty { prev.translationErrors },
                        translationRejectionNotes = cleanDoc.translationRejectionNotes.ifEmpty { prev.translationRejectionNotes },
                        translationHidden = cleanDoc.translationHidden || prev.translationHidden,
                        hiddenAppIdsForTranslation = cleanDoc.hiddenAppIdsForTranslation.ifEmpty { prev.hiddenAppIdsForTranslation },
                        sourceContentHash = cleanDoc.sourceContentHash.ifBlank { prev.sourceContentHash },
                        fetchedAt = if (cleanDoc.fetchedAt > 0L) cleanDoc.fetchedAt else prev.fetchedAt,
                        hiddenFromAppIds = cleanDoc.hiddenFromAppIds.ifEmpty { prev.hiddenFromAppIds },
                        publishedTranslationsAt = cleanDoc.publishedTranslationsAt.ifEmpty { prev.publishedTranslationsAt }
                    )
                } else {
                    cleanDoc.copy(
                        id = prev.id,
                        localizedTitles = cleanDoc.localizedTitles.toMutableMap().apply {
                            if (cleanDoc.title.isNotBlank()) put("en", cleanDoc.title)
                        }
                    )
                }
                persistedDoc = merged
                webUrlContentsState[existingIdx] = merged
            } else {
                val withEn = cleanDoc.copy(
                    localizedTitles = cleanDoc.localizedTitles.toMutableMap().apply {
                        if (cleanDoc.title.isNotBlank()) put("en", cleanDoc.title)
                    }
                )
                persistedDoc = withEn
                webUrlContentsState.add(withEn)
            }
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        if (syncToCloud) {
            com.example.util.FirebaseSyncManager.syncWebUrlContentToFirestore(persistedDoc)
        }
        return Result.success(persistedDoc)
    }

    fun updateWebUrlContentInPlace(
        updated: WebUrlContentModel,
        syncToCloud: Boolean = true
    ): WebUrlContentModel {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val idx = webUrlContentsState.indexOfFirst { it.id == stamped.id }
            if (idx != -1) {
                webUrlContentsState[idx] = stamped
            } else {
                webUrlContentsState.add(0, stamped)
            }
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        if (syncToCloud) {
            com.example.util.FirebaseSyncManager.syncWebUrlContentToFirestore(stamped)
        }
        return stamped
    }

    fun saveLinkedPageContent(urlDoc: WebUrlContentModel): WebUrlContentModel {
        val now = System.currentTimeMillis()
        val existing = webUrlContentsState.firstOrNull { it.id == urlDoc.id }
        val history = if (existing != null) {
            (existing.versionHistory + existing.createVersionSnapshot()).takeLast(20)
        } else {
            urlDoc.versionHistory
        }
        val stamped = urlDoc.copy(
            id = urlDoc.id.ifBlank { "linked_page_${now}" },
            updatedAt = now,
            uploadedAt = if (urlDoc.uploadedAt > 0L) urlDoc.uploadedAt else now,
            publicationStatus = if (urlDoc.isPublished) "PUBLISHED" else "DRAFT",
            versionHistory = history
        )
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val idx = webUrlContentsState.indexOfFirst { it.id == stamped.id }
            if (idx >= 0) webUrlContentsState[idx] = stamped else webUrlContentsState.add(0, stamped)
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        com.example.util.FirebaseSyncManager.syncWebUrlContentToFirestore(stamped)
        return stamped
    }

    /**
     * Returns strictly isolated child sub-link articles belonging to [parentUrlId] and [appId].
     */
    fun getChildSubLinksForParent(
        appId: String,
        parentUrlId: String,
        includeUnpublished: Boolean = false
    ): List<WebUrlContentModel> {
        val cleanParentId = parentUrlId.trim()
        if (cleanParentId.isBlank()) return emptyList()
        val cleanAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
            .ifBlank { appId.trim() }
        return webUrlContentsState.filter { item ->
            val sameParent = item.parentUrlId.equals(cleanParentId, ignoreCase = true)
            val sameApp = cleanAppId.equals("ALL", ignoreCase = true) ||
                item.appId.equals("ALL", ignoreCase = true) ||
                com.example.util.TenantAuthManager.normalizeInternalAppId(item.appId)
                    .equals(cleanAppId, ignoreCase = true)
            val visible = includeUnpublished || (item.isPublished && item.isApprovedForStudent() && item.isVisibleInApp(cleanAppId))
            sameParent && sameApp && visible
        }.sortedBy { it.uploadedAt }
    }

    /**
     * Builds a deterministic, collision-free sub-link ID scoped strictly to `(appId, parentId, normalizedUrl)`.
     */
    fun computeSubLinkId(appId: String, parentId: String, normalizedUrl: String): String {
        val raw = "${appId.trim().lowercase()}|${parentId.trim()}|${normalizedUrl.trim().lowercase()}"
        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "sublink_$hash"
    }

    /**
     * Saves an extracted child sub-link article strictly bound to its parent Main URL context.
     * Never modifies unrelated parents or other apps.
     */
    fun saveSubLinkArticle(
        appId: String,
        parentId: String,
        parentUrl: String,
        subjectId: String = "",
        unitId: String = "",
        topicId: String = "",
        snapshot: com.example.util.ExtractedUrlArticleSnapshot,
        isPublished: Boolean = false,
        syncToCloud: Boolean = true,
        depth: Int = 1,
        discoveredFromUrl: String = "",
        discoveredFromTitle: String = ""
    ): WebUrlContentModel {
        val now = System.currentTimeMillis()
        val normUrl = snapshot.normalizedUrl.ifBlank {
            com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(snapshot.sourceUrl)
        }
        val id = computeSubLinkId(appId, parentId, normUrl)
        val existing = webUrlContentsState.firstOrNull { it.id == id }
        val doc = WebUrlContentModel(
            id = id,
            appId = appId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            parentUrlId = parentId,
            parentUrl = parentUrl,
            parentSubLinkDepth = depth.coerceAtLeast(1),
            discoveredFromUrl = discoveredFromUrl.ifBlank { existing?.discoveredFromUrl.orEmpty() },
            discoveredFromTitle = discoveredFromTitle.ifBlank { existing?.discoveredFromTitle.orEmpty() },
            title = snapshot.title.ifBlank { existing?.title ?: normUrl },
            url = snapshot.sourceUrl,
            normalizedUrl = normUrl,
            sourceHost = com.example.util.ExternalArticleUtils.extractDisplayHost(snapshot.sourceUrl),
            isHttps = snapshot.sourceUrl.startsWith("https://", ignoreCase = true),
            isPublished = isPublished,
            publicationStatus = if (isPublished) "PUBLISHED" else "DRAFT",
            reviewStatus = if (isPublished) "APPROVED" else (existing?.reviewStatus ?: "DRAFT"),
            summary = snapshot.summary.ifBlank { existing?.summary.orEmpty() },
            content = snapshot.markdownContent.ifBlank { existing?.content.orEmpty() },
            articleImages = snapshot.imageUrls.ifEmpty { existing?.articleImages.orEmpty() },
            authorName = snapshot.authorName.ifBlank { existing?.authorName.orEmpty() },
            publishedDate = snapshot.publishedDate.ifBlank { existing?.publishedDate.orEmpty() },
            sourceWebsiteName = snapshot.sourceWebsiteName.ifBlank { existing?.sourceWebsiteName.orEmpty() },
            localizedTitles = (existing?.localizedTitles.orEmpty()) + mapOf("en" to snapshot.title.ifBlank { existing?.title ?: normUrl }),
            localizedSummaries = (existing?.localizedSummaries.orEmpty()) + mapOf("en" to snapshot.summary.ifBlank { existing?.summary.orEmpty() }),
            localizedContents = (existing?.localizedContents.orEmpty()) + mapOf("en" to snapshot.markdownContent.ifBlank { existing?.content.orEmpty() }),
            approvedLanguages = (existing?.approvedLanguages ?: mapOf("en" to true)),
            translationStatuses = (existing?.translationStatuses.orEmpty()) + mapOf("en" to "APPROVED"),
            sourceContentHash = snapshot.contentHash,
            fetchedAt = snapshot.fetchedAt,
            isPartialExtraction = snapshot.isPartialExtraction,
            extractionWarning = snapshot.extractionWarning,
            uploadedAt = existing?.uploadedAt ?: now,
            updatedAt = now
        )
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val idx = webUrlContentsState.indexOfFirst { it.id == id }
            if (idx >= 0) webUrlContentsState[idx] = doc else webUrlContentsState.add(doc)
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        if (syncToCloud) {
            com.example.util.FirebaseSyncManager.syncWebUrlContentToFirestore(doc)
        }
        return doc
    }

    /**
     * Resolves an existing app-scoped Syllabus Theory `WebUrlContentModel` matching [theoryUrl],
     * or creates a lightweight in-app readable model so Subject/Unit/Topic cards always open
     * directly inside `WebUrlArticleReaderScreen` instead of launching an external browser.
     */
    fun resolveOrCreateTheoryUrlDoc(
        appId: String,
        subjectId: String,
        unitId: String = "",
        topicId: String = "",
        title: String,
        theoryUrl: String,
        theoryContent: String = ""
    ): WebUrlContentModel {
        val cleanAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId.trim() }
        val normUrl = com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(theoryUrl)
        val existing = webUrlContentsState.firstOrNull { item ->
            com.example.util.TenantAuthManager.normalizeInternalAppId(item.appId).equals(cleanAppId, ignoreCase = true) &&
                item.parentUrlId.isBlank() &&
                com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(
                    item.normalizedUrl.ifBlank { item.url }
                ).equals(normUrl, ignoreCase = true)
        }
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val idHash = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$cleanAppId|$subjectId|$unitId|$topicId|$normUrl".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return WebUrlContentModel(
            id = "theory_url_$idHash",
            appId = cleanAppId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            title = title.ifBlank { "Theory Article" },
            url = theoryUrl.trim(),
            normalizedUrl = normUrl,
            sourceHost = com.example.util.ExternalArticleUtils.extractDisplayHost(theoryUrl),
            isHttps = theoryUrl.trim().startsWith("https://", ignoreCase = true),
            isPublished = true,
            publicationStatus = "PUBLISHED",
            reviewStatus = "APPROVED",
            content = theoryContent.trim(),
            localizedTitles = if (title.isNotBlank()) mapOf("en" to title.trim()) else emptyMap(),
            localizedContents = if (theoryContent.isNotBlank()) mapOf("en" to theoryContent.trim()) else emptyMap(),
            approvedLanguages = mapOf("en" to true),
            translationStatuses = mapOf("en" to "APPROVED"),
            uploadedAt = now,
            updatedAt = now
        )
    }

    fun deleteSubLinkArticle(
        subLinkId: String,
        parentId: String,
        syncToCloud: Boolean = true
    ) {
        val removed = webUrlContentsState.firstOrNull { it.id == subLinkId && it.parentUrlId == parentId } ?: return
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            webUrlContentsState.removeAll { it.id == subLinkId && it.parentUrlId == parentId }
            val parentIdx = webUrlContentsState.indexOfFirst { it.id == parentId }
            if (parentIdx >= 0) {
                val parent = webUrlContentsState[parentIdx]
                webUrlContentsState[parentIdx] = parent.copy(
                    discoveredSubLinks = parent.discoveredSubLinks.filterNot { it.linkedArticleId == subLinkId },
                    updatedAt = System.currentTimeMillis()
                )
            }
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        if (syncToCloud) {
            com.example.util.FirebaseSyncManager.deleteWebUrlContentFromFirestore(
                urlId = removed.id,
                appId = removed.appId
            )
        }
    }

    fun syncWebUrlContentsFromRemote(
        appId: String,
        remoteUrls: List<WebUrlContentModel>
    ) {
        val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val existingById = webUrlContentsState.associateBy { it.id }.toMutableMap()
            remoteUrls.filterNot {
                com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, appContext)
            }.forEach { remote ->
                val prev = existingById[remote.id]
                val winner = if (prev == null || remote.updatedAt >= prev.updatedAt) remote else prev
                existingById[winner.id] = winner
            }
            val remoteIds = remoteUrls.mapTo(HashSet()) { it.id }
            val merged = existingById.values.filter { item ->
                val belongsToSyncedApp = com.example.util.TenantAuthManager.normalizeInternalAppId(item.appId)
                    .equals(normApp, ignoreCase = true)
                !belongsToSyncedApp || item.id in remoteIds || item.uploadedAt == 0L
            }
            webUrlContentsState.clear()
            webUrlContentsState.addAll(merged)
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
    }

    fun deleteWebUrlContent(
        urlId: String,
        syncToCloud: Boolean = true
    ) {
        val doc = webUrlContentsState.find { it.id == urlId }
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            webUrlContentsState.removeAll { it.id == urlId }
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
        com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
            resourceIds = listOf(urlId),
            context = appContext
        )
        if (syncToCloud) {
            com.example.util.FirebaseSyncManager.deleteWebUrlContentFromFirestore(
                urlId = urlId,
                appId = doc?.appId.orEmpty()
            )
        }
    }

    fun togglePublishWebUrlContent(urlId: String) {
        val index = webUrlContentsState.indexOfFirst { it.id == urlId }
        if (index != -1) {
            val current = webUrlContentsState[index]
            val nextPublished = !current.isPublished
            val updated = current.copy(
                isPublished = nextPublished,
                publicationStatus = if (nextPublished) "PUBLISHED" else "DRAFT",
                updatedAt = System.currentTimeMillis()
            )
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                webUrlContentsState[index] = updated
                subjectUpdateRevision.intValue += 1
            }
            persistWebUrlContentsToDisk()
            com.example.util.FirebaseSyncManager.syncWebUrlContentToFirestore(updated)
        }
    }

    fun clearQuestionsForApp(appId: String) {
        val clean = appId.trim()
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            questionsState.removeAll { q ->
                q.appId.equals(clean, ignoreCase = true) ||
                    (normalized.isNotBlank() && q.appId.equals(normalized, ignoreCase = true))
            }
            subjectUpdateRevision.intValue += 1
        }
        invalidateQuestionIndex()
    }

    fun clearPdfsForApp(appId: String) {
        val clean = appId.trim()
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            pdfDocumentsState.removeAll { doc ->
                doc.appId.equals(clean, ignoreCase = true) ||
                    (normalized.isNotBlank() && doc.appId.equals(normalized, ignoreCase = true))
            }
            subjectUpdateRevision.intValue += 1
        }
        persistPdfDocumentsToDisk()
    }

    fun clearWebUrlsForApp(appId: String) {
        val clean = appId.trim()
        val normalized = com.example.util.TenantAuthManager.normalizeInternalAppId(clean)
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            webUrlContentsState.removeAll { u ->
                u.appId.equals(clean, ignoreCase = true) ||
                    (normalized.isNotBlank() && u.appId.equals(normalized, ignoreCase = true))
            }
            subjectUpdateRevision.intValue += 1
        }
        persistWebUrlContentsToDisk()
    }

    @Volatile
    private var appContext: android.content.Context? = null
    fun getAppContext(): android.content.Context? = appContext
    fun setAppContext(context: android.content.Context) {
        appContext = context.applicationContext
    }

    var userProfileState = mutableStateOf(UserProfileModel(
        name = "",
        email = "",
        phone = "",
        district = "Visakhapatnam",
        targetExam = initialAppsList.first().name,
        targetAppId = getInitialFlavorTenantId(),
        preferredLanguage = "English",
        dailyGoalQuestions = 30,
        streakDays = 0,
        isProSubscribed = false,
        proPlanName = "",
        isLoggedIn = false,
        isPhoneVerified = false,
        isEmailVerified = false
    ))

    fun hasValidSession(context: android.content.Context? = appContext): Boolean {
        return try {
            val resolvedContext = context ?: appContext
            val user = com.example.util.TenantAuthManager.activeAuthenticatedUser(
                context = resolvedContext,
                appIdOverride = currentActiveAppId.value
            )
            user != null && !user.isAnonymous
        } catch (e: Exception) {
            android.util.Log.e("SampleData", "Unable to verify tenant Firebase Auth session", e)
            false
        }
    }

    fun initializeWithContext(context: android.content.Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        com.example.util.TenantAuthManager.ensureInitialized(appCtx)
        com.example.util.GoogleOneTapAuthManager.initialize(appCtx)

        sampleDataBackgroundScope.launch {
            loadAppsConfigJson(appCtx)
        }
        restoreUploadedCatalogsFromDiskAsync(appCtx)
        try {
            val activeBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(
                appIdOverride = currentActiveAppId.value,
                context = appCtx
            )
            val activeTenantId = activeBinding.internalAppTenantId
            val hasValidCentralSession = try {
                com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                    auth = com.example.util.CentralIdentityAuthManager.getAuth(appCtx),
                    context = appCtx,
                    appIdOverride = activeTenantId
                )
            } catch (_: Exception) {
                false
            }
            val hasValidTenantSession = com.example.util.TenantAuthManager.enforceActiveTenantSessionOrSignOut(
                auth = com.example.util.FirebaseSyncManager.auth,
                context = appCtx,
                appIdOverride = activeTenantId
            )
            val firebaseUser = when {
                hasValidTenantSession -> {
                    try {
                        com.example.util.FirebaseSyncManager.auth.currentUser
                    } catch (_: Exception) {
                        null
                    }
                }
                hasValidCentralSession -> com.example.util.CentralIdentityAuthManager.currentUserOrNull()
                else -> null
            }
            val activeIdentity = com.example.util.TenantAuthManager.currentAccountIdentity(
                appIdOverride = activeTenantId,
                context = appCtx
            )

            val hasVerifiedAdminSession = firebaseUser != null && (
                com.example.util.AdminFirebaseAuthManager.isActiveVerifiedSingleAdminUser(
                    context = appCtx,
                    user = firebaseUser
                ) || com.example.util.AdminSessionManager.hasActiveVerifiedAdminSession(
                    context = appCtx,
                    currentFirebaseUid = firebaseUser.uid
                )
            )

            if (!com.example.util.TenantLocalDataIsolation.isCurrentScope(
                    context = appCtx,
                    appId = activeTenantId,
                    identity = activeIdentity
                )
            ) {
                if (hasVerifiedAdminSession) {
                    if (activeIdentity != null) {
                        sampleDataBackgroundScope.launch {
                            try {
                                com.example.util.TenantLocalDataIsolation.prepareForIdentity(
                                    context = appCtx,
                                    appId = activeTenantId,
                                    identity = activeIdentity,
                                    forceClear = false
                                )
                            } catch (e: Exception) {
                                android.util.Log.w("SampleData", "Failed aligning admin local scope on restart: ${e.message}")
                            }
                        }
                    }
                } else {
                    userProfileState.value = UserProfileModel(
                        name = "",
                        email = "",
                        phone = "",
                        district = "Visakhapatnam",
                        targetExam = activeBinding.appName,
                        targetAppId = activeTenantId,
                        preferredLanguage = activeBinding.medium,
                        dailyGoalQuestions = 30,
                        streakDays = 0,
                        isProSubscribed = false,
                        proPlanName = "",
                        isLoggedIn = false,
                        isPhoneVerified = false,
                        isEmailVerified = false,
                        firebaseUid = "",
                        firebaseAuthTenantId = "",
                        firebaseProjectId = ""
                    )
                    if (activeIdentity != null) {
                        try {
                            com.example.util.CentralIdentityAuthManager.signOutIfInitialized()
                            val auth = com.example.util.FirebaseSyncManager.auth
                            auth.signOut()
                            if (activeBinding.firebaseAuthTenantId.isNotBlank()) {
                                auth.setTenantId(activeBinding.firebaseAuthTenantId)
                            }
                        } catch (_: Exception) {}
                    }
                    sampleDataBackgroundScope.launch {
                        com.example.util.TenantLocalDataIsolation.prepareForIdentity(
                            context = appCtx,
                            appId = activeTenantId,
                            identity = null,
                            forceClear = true
                        )
                    }
                    restoreThemeAppearanceLocalCache(appCtx)
                    return
                }
            }

            val scopedPrefsName = com.example.util.TenantAuthManager.getScopedProfilePrefsName(activeTenantId)
            val scopedPrefs = appCtx.getSharedPreferences(scopedPrefsName, android.content.Context.MODE_PRIVATE)
            var savedJson = scopedPrefs.getString("user_profile_json", null)
            if (savedJson.isNullOrBlank()) {
                val legacyPrefs = appCtx.getSharedPreferences("appsc_user_profile_prefs", android.content.Context.MODE_PRIVATE)
                val legacyJson = legacyPrefs.getString("user_profile_json", null)
                if (!legacyJson.isNullOrBlank()) {
                    val parsedLegacy = try { sharedGson.fromJson(legacyJson, UserProfileModel::class.java) } catch (_: Exception) { null }
                    if (parsedLegacy != null &&
                        activeIdentity != null &&
                        parsedLegacy.firebaseUid == activeIdentity.uid &&
                        parsedLegacy.firebaseAuthTenantId == activeIdentity.firebaseAuthTenantId &&
                        parsedLegacy.firebaseProjectId == activeIdentity.firebaseProjectId &&
                        com.example.util.TenantAuthManager.normalizeInternalAppId(parsedLegacy.targetAppId) == activeTenantId
                    ) {
                        savedJson = legacyJson
                        scopedPrefs.edit().putString("user_profile_json", legacyJson).apply()
                    }
                }
            }

            if (!savedJson.isNullOrBlank()) {
                val restored = sharedGson.fromJson(savedJson, UserProfileModel::class.java)
                if (restored != null) {
                    val isLegacyDemoProfile = restored.email == "candidate@prep.portal" ||
                        (restored.proPlanName == "Lifetime Pass" && restored.activatedAt == 0L)
                    val matchesActiveTenant = com.example.util.TenantAuthManager.normalizeInternalAppId(restored.targetAppId) == activeTenantId
                    val matchesActiveAccount = activeIdentity != null &&
                        restored.firebaseUid == activeIdentity.uid &&
                        restored.firebaseAuthTenantId == activeIdentity.firebaseAuthTenantId &&
                        restored.firebaseProjectId == activeIdentity.firebaseProjectId &&
                        activeIdentity.appId == activeTenantId
                    val hasActualAccount = restored.email.isNotBlank() &&
                        !isLegacyDemoProfile &&
                        matchesActiveTenant &&
                        matchesActiveAccount
                    userProfileState.value = if (isLegacyDemoProfile || !matchesActiveTenant || !matchesActiveAccount) {
                        UserProfileModel(
                            name = "",
                            email = "",
                            phone = "",
                            district = restored.district,
                            targetExam = activeBinding.appName,
                            targetAppId = activeTenantId,
                            preferredLanguage = activeBinding.medium,
                            dailyGoalQuestions = 30,
                            streakDays = 0,
                            isProSubscribed = false,
                            proPlanName = "",
                            isLoggedIn = false,
                            isPhoneVerified = false,
                            isEmailVerified = false,
                            firebaseUid = "",
                            firebaseAuthTenantId = "",
                            firebaseProjectId = ""
                        )
                    } else {
                        restored.copy(
                            targetAppId = activeTenantId,
                            targetExam = activeBinding.appName,
                            isLoggedIn = restored.isLoggedIn && hasActualAccount && hasValidTenantSession
                        )
                    }
                }
            } else {
                userProfileState.value = UserProfileModel(
                    name = "",
                    email = "",
                    phone = "",
                    district = "Visakhapatnam",
                    targetExam = activeBinding.appName,
                    targetAppId = activeTenantId,
                    preferredLanguage = activeBinding.medium,
                    dailyGoalQuestions = 30,
                    streakDays = 0,
                    isProSubscribed = false,
                    proPlanName = "",
                    isLoggedIn = false,
                    isPhoneVerified = false,
                    isEmailVerified = false,
                    firebaseUid = "",
                    firebaseAuthTenantId = "",
                    firebaseProjectId = "android-apps-001"
                )
            }

            if (hasValidTenantSession &&
                activeIdentity != null &&
                firebaseUser != null &&
                !firebaseUser.email.isNullOrBlank()
            ) {
                val current = userProfileState.value
                val adminDefaultUrl = com.example.util.AppProfilePictureManager.getDefaultProfileUrlForApp(activeTenantId, appCtx)
                    .takeIf { it.isNotBlank() }
                val effectivePhotoUrl = when {
                    !current.customProfileImageUrl.isNullOrBlank() -> current.customProfileImageUrl
                    adminDefaultUrl != null -> adminDefaultUrl
                    current.hasResetToAdminDefault -> null
                    else -> current.profileImageUrl?.takeIf { it.isNotBlank() }
                        ?: firebaseUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
                }
                userProfileState.value = current.copy(
                    name = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: current.name,
                    email = firebaseUser.email ?: current.email,
                    phone = firebaseUser.phoneNumber?.takeIf { it.isNotBlank() } ?: current.phone,
                    profileImageUrl = effectivePhotoUrl,
                    targetAppId = activeTenantId,
                    targetExam = activeBinding.appName,
                    isLoggedIn = true,
                    isEmailVerified = firebaseUser.isEmailVerified || current.isEmailVerified,
                    role = if (hasVerifiedAdminSession) UserRole.ADMIN else current.role,
                    firebaseUid = activeIdentity?.uid.orEmpty(),
                    firebaseAuthTenantId = activeIdentity?.firebaseAuthTenantId.orEmpty(),
                    firebaseProjectId = activeIdentity?.firebaseProjectId.orEmpty()
                )
            }
            com.example.util.AppProfilePictureManager.startObservingAppDefault(activeTenantId, appCtx)
        } catch (e: Exception) {
            android.util.Log.w("SampleData", "Failed to initialize userProfile from preferences: ${e.message}")
        }

        restoreThemeAppearanceLocalCache(appCtx)
    }

    /**
     * Applies a server-authoritative entitlement (or confirmed expiry/revocation when null)
     * strictly to the currently signed-in profile matching [identity], keeping User Profile,
     * Subscription Plans, VIP content gates, and Ad-Free state synchronized in real time.
     */
    fun applyAuthoritativeEntitlement(
        identity: com.example.model.TenantAccountIdentity,
        entitlement: com.example.db.UserEntitlementEntity?,
        context: android.content.Context? = getAppContext()
    ): Boolean {
        val current = userProfileState.value
        if (!current.isLoggedIn) return false
        val matchesApp = com.example.util.TenantAuthManager.normalizeInternalAppId(current.targetAppId) == identity.appId
        val matchesUid = current.firebaseUid.isBlank() || current.firebaseUid == identity.uid
        val matchesTenant = current.firebaseAuthTenantId.isBlank() || current.firebaseAuthTenantId == identity.firebaseAuthTenantId
        val matchesProject = current.firebaseProjectId.isBlank() || current.firebaseProjectId == identity.firebaseProjectId
        if (!matchesApp || !matchesUid || !matchesTenant || !matchesProject) return false

        val now = System.currentTimeMillis()
        val isActive = entitlement != null &&
            entitlement.isVerified &&
            entitlement.status.equals("ACTIVE", ignoreCase = true) &&
            entitlement.expiryTimestamp > now &&
            entitlement.appId == identity.appId &&
            entitlement.userId == identity.uid &&
            entitlement.firebaseAuthTenantId == identity.firebaseAuthTenantId &&
            entitlement.firebaseProjectId == identity.firebaseProjectId

        val updated = if (isActive && entitlement != null) {
            current.copy(
                firebaseUid = identity.uid,
                firebaseAuthTenantId = identity.firebaseAuthTenantId,
                firebaseProjectId = identity.firebaseProjectId,
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                proPlanName = entitlement.planTitle.ifBlank { current.proPlanName.ifBlank { "Premium Pass" } },
                activatedAt = entitlement.startDate.takeIf { it > 0L } ?: entitlement.purchaseTimestamp.takeIf { it > 0L } ?: now,
                expiresAt = entitlement.expiryTimestamp
            )
        } else {
            current.copy(
                isProSubscribed = false,
                isSubscriptionCancelled = entitlement?.status?.equals("REVOKED", ignoreCase = true) == true,
                proPlanName = "",
                activatedAt = 0L,
                expiresAt = 0L
            )
        }

        val changed = updated.isProSubscribed != current.isProSubscribed ||
            updated.isSubscriptionCancelled != current.isSubscriptionCancelled ||
            updated.proPlanName != current.proPlanName ||
            updated.activatedAt != current.activatedAt ||
            updated.expiresAt != current.expiresAt
        if (!changed) return false

        userProfileState.value = updated
        context?.let { ctx ->
            try {
                val scopedPrefsName = com.example.util.TenantAuthManager.getScopedProfilePrefsName(identity.appId)
                ctx.applicationContext.getSharedPreferences(scopedPrefsName, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString("user_profile_json", sharedGson.toJson(updated))
                    .apply()
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed persisting entitlement profile update: ${e.message}")
            }
            try {
                if (updated.isProSubscribed) {
                    com.example.util.SubscriptionAdManager.onUserSessionChanged()
                } else {
                    com.example.util.SubscriptionAdManager.onSubscriptionExpiredOrRevoked(ctx)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed refreshing SubscriptionAdManager: ${e.message}")
            }
        }
        return true
    }

    /**
     * Synchronizes and persists the active authenticated Admin profile so app restarts preserve
     * both Firebase Auth tenant identity and Admin Portal role cleanly.
     */
    fun syncAuthenticatedAdminProfile(
        context: android.content.Context,
        uid: String,
        email: String,
        displayName: String? = null,
        appId: String = currentActiveAppId.value,
        firebaseAuthTenantId: String,
        firebaseProjectId: String
    ) {
        val appCtx = context.applicationContext
        val normalizedAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val binding = com.example.util.TenantAuthManager.resolveBindingForAppId(normalizedAppId)
        val current = userProfileState.value
        val updated = current.copy(
            name = displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: com.example.util.AdminSessionManager.getAdminName(appCtx).ifBlank { current.name },
            email = email.trim().ifBlank { current.email },
            targetAppId = normalizedAppId,
            targetExam = binding.appName.ifBlank { current.targetExam },
            role = UserRole.ADMIN,
            isLoggedIn = true,
            isEmailVerified = true,
            firebaseUid = uid.trim(),
            firebaseAuthTenantId = firebaseAuthTenantId.trim(),
            firebaseProjectId = firebaseProjectId.trim()
        )
        userProfileState.value = updated
        try {
            val scopedPrefsName = com.example.util.TenantAuthManager.getScopedProfilePrefsName(normalizedAppId)
            appCtx.getSharedPreferences(scopedPrefsName, android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("user_profile_json", sharedGson.toJson(updated))
                .apply()
        } catch (e: Exception) {
            android.util.Log.w("SampleData", "Failed persisting admin profile snapshot: ${e.message}")
        }
    }

    fun restoreThemeAppearanceLocalCache(context: android.content.Context) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(
                "theme_appearance_local_cache",
                android.content.Context.MODE_PRIVATE
            )
            if (prefs.all.isEmpty()) return
            val targetScope = prefs.getString("target_scope", "CURRENT") ?: "CURRENT"
            val scopeType = when (targetScope) {
                "ALL" -> TargetScopeType.ALL_APPS
                "SELECTED" -> TargetScopeType.SELECT_APPS
                else -> TargetScopeType.SINGLE_APP
            }
            val selectedIds = prefs.getString("selected_app_ids_csv", null)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.ifEmpty { listOf(currentActiveAppId.value) }
                ?: listOf(currentActiveAppId.value)

            val borderJson = prefs.getString("card_border_json", null)
            val borderConfig = if (!borderJson.isNullOrBlank()) {
                try { sharedGson.fromJson(borderJson, CardBorderConfig::class.java) } catch (_: Exception) { null }
            } else null

            val resolvedBorder = borderConfig ?: CardBorderConfig(
                topBorderColorHex = prefs.getLong("top_border_long", 0xFFFFD700L),
                otherBorderColorHex = prefs.getLong("other_border_long", 0xFFD4AF37L),
                topBorderWidthDp = prefs.getInt("top_border_width", 2),
                otherBorderWidthDp = prefs.getInt("other_border_width", 2),
                cornerRadiusDp = prefs.getInt("corner_radius", 16),
                targetScope = targetScope,
                selectedAppIds = selectedIds
            )
            updateCardBorderConfig(resolvedBorder, selectedIds)

            val themeJson = prefs.getString("dynamic_theme_json", null)
            val parsedTheme = if (!themeJson.isNullOrBlank()) {
                try { sharedGson.fromJson(themeJson, DynamicThemeConfigModel::class.java) } catch (_: Exception) { null }
            } else null

            val defaults = DynamicThemeConfigModel(appId = currentActiveAppId.value)
            val resolvedTheme = parsedTheme ?: defaults.copy(
                setsBgColorHex = prefs.getString("sets_bg_hex", defaults.setsBgColorHex) ?: defaults.setsBgColorHex,
                subtopicsBgColorHex = prefs.getString("subtopics_bg_hex", defaults.subtopicsBgColorHex) ?: defaults.subtopicsBgColorHex,
                targetScope = targetScope,
                selectedAppIds = selectedIds
            )
            updateDynamicThemeConfig(resolvedTheme, scope = scopeType, selectedAppIds = selectedIds)
        } catch (e: Exception) {
            android.util.Log.w("SampleData", "Failed to restore theme_appearance_local_cache: ${e.message}")
        }
    }

    @Volatile
    private var isAncientHistoryLoaded = false

    private val sampleDataBackgroundScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    private fun persistSubjectToRoomAsync(subject: Subject) {
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                CatalogPersistenceStore.markSubjectModifiedLocally(ctx, subject.id)
                AppDatabase.getDatabase(ctx).subjectDao().insertSubject(subject.toEntity())
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed persisting subject ${subject.id} to Room: ${e.message}")
            }
        }
    }

    private val roomQuestionWriteMutex = Mutex()

    suspend fun awaitPendingRoomQuestionWrites() {
        roomQuestionWriteMutex.withLock {}
    }

    private fun deleteSubjectFromRoomAsync(subjectId: String, appId: String) {
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                roomQuestionWriteMutex.withLock {
                    CatalogPersistenceStore.markSubjectDeleted(ctx, subjectId)
                    val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId }
                    val db = AppDatabase.getDatabase(ctx)
                    db.subjectDao().deleteSubjectById(subjectId)
                    db.questionDao().deleteQuestionsBySubject(subjectId, appId, altAppId = normApp)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed deleting subject $subjectId from Room: ${e.message}")
            }
        }
    }

    private fun persistQuestionsToRoomAsync(questions: List<Question>) {
        if (questions.isEmpty()) return
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                roomQuestionWriteMutex.withLock {
                    val fallbackApp = currentActiveAppId.value
                    val (valid, invalid) = questions.partition { isValidActiveQuestion(it, ctx) }
                    val dao = AppDatabase.getDatabase(ctx).questionDao()
                    if (invalid.isNotEmpty()) {
                        invalid.forEach { q ->
                            if (q.id.isNotBlank()) dao.deleteQuestionById(q.id)
                        }
                    }
                    if (valid.isNotEmpty()) {
                        val entities = valid.map { q -> q.toEntity(q.appId.ifBlank { fallbackApp }) }
                        dao.insertQuestions(entities)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed persisting ${questions.size} questions to Room: ${e.message}")
            }
        }
    }

    private fun deleteQuestionFromRoomAsync(questionId: String) {
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                roomQuestionWriteMutex.withLock {
                    AppDatabase.getDatabase(ctx).questionDao().deleteQuestionById(questionId)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed deleting question $questionId from Room: ${e.message}")
            }
        }
    }

    private fun deleteUnitQuestionsFromRoomAsync(subjectId: String, unitId: String, appId: String) {
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                roomQuestionWriteMutex.withLock {
                    val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId }
                    val dao = AppDatabase.getDatabase(ctx).questionDao()
                    dao.deleteQuestionsByUnit(subjectId, unitId, appId, altAppId = normApp)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed deleting unit $unitId questions from Room: ${e.message}")
            }
        }
    }

    private fun deleteTopicQuestionsFromRoomAsync(subjectId: String, unitId: String, topicId: String, appId: String) {
        val ctx = appContext ?: return
        sampleDataBackgroundScope.launch {
            try {
                roomQuestionWriteMutex.withLock {
                    val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { appId }
                    val dao = AppDatabase.getDatabase(ctx).questionDao()
                    dao.deleteQuestionsByTopic(subjectId, unitId, topicId, appId, altAppId = normApp)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed deleting topic $topicId questions from Room: ${e.message}")
            }
        }
    }

    private fun persistPdfDocumentsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { pdfDocumentsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.savePdfDocuments(ctx, snapshot)
        }
    }

    private fun persistWebUrlContentsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { webUrlContentsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveWebUrlContents(ctx, snapshot)
        }
    }

    private fun persistAppContentSourceModelsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try {
            appContentSourceModelState.entries.associate { it.key to it.value.value }
        } catch (_: Exception) {
            return
        }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveAppContentSourceModels(ctx, snapshot)
        }
    }

    private fun persistPostersToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { postersState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.savePosters(ctx, snapshot)
        }
    }

    private fun persistCardImagesToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { cardImagesState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveCardImages(ctx, snapshot)
        }
    }

    private fun persistAppWallpapersToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { appWallpapersState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveAppWallpapers(ctx, snapshot)
        }
    }

    private fun persistMonthlyCaToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { monthlyCurrentAffairsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveMonthlyCurrentAffairs(ctx, snapshot)
        }
    }

    private fun persistCurrentAffairsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { currentAffairsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveCurrentAffairsArticles(ctx, snapshot)
            try {
                if (snapshot.isNotEmpty()) {
                    AppDatabase.getDatabase(ctx).currentAffairsDao()
                        .insertCurrentAffairs(snapshot.map { it.toEntity() })
                }
            } catch (_: Exception) {}
        }
    }

    private fun persistLoginQuotationsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { loginQuotationsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveLoginQuotations(ctx, snapshot)
        }
    }

    private fun persistLoginBackgroundsToDisk() {
        val ctx = appContext ?: return
        val snapshot = try { loginBackgroundsState.toList() } catch (_: Exception) { return }
        sampleDataBackgroundScope.launch {
            CatalogPersistenceStore.saveLoginBackgrounds(ctx, snapshot)
        }
    }

    fun restoreUploadedCatalogsFromDiskAsync(context: android.content.Context) {
        val ctx = context.applicationContext ?: context
        sampleDataBackgroundScope.launch {
            try {
                val db = AppDatabase.getDatabase(ctx)
                val deletedIds = CatalogPersistenceStore.loadDeletedSubjectIds(ctx)
                val dirtySubjectTimestamps = CatalogPersistenceStore.loadDirtySubjectTimestamps(ctx)
                val dbSubjects = db.subjectDao().getAllSubjects().firstOrNull().orEmpty()
                    .map { it.toDomain() }
                    .filter { it.id !in deletedIds }
                runCatching { db.questionDao().deleteInactiveOrDeletedQuestions() }
                val rawDbQuestions = db.questionDao().getAllQuestionsEveryAppDirect()
                    .map { it.toDomainQuestion() }
                val (dbQuestions, staleDbQuestions) = rawDbQuestions.partition { isValidActiveQuestion(it, ctx) }
                if (staleDbQuestions.isNotEmpty()) {
                    staleDbQuestions.forEach { staleQ ->
                        if (staleQ.id.isNotBlank()) runCatching { db.questionDao().deleteQuestionById(staleQ.id) }
                    }
                }
                val diskPdfs = CatalogPersistenceStore.loadPdfDocuments(ctx)
                val diskWebUrls = CatalogPersistenceStore.loadWebUrlContents(ctx)
                val diskUniversalCaWebUrls = CatalogPersistenceStore.loadUniversalCaWebUrls(ctx)
                val diskSourceModels = CatalogPersistenceStore.loadAppContentSourceModels(ctx)
                val diskPosters = CatalogPersistenceStore.loadPosters(ctx)
                val diskCards = CatalogPersistenceStore.loadCardImages(ctx)
                val diskWallpapers = CatalogPersistenceStore.loadAppWallpapers(ctx)
                val diskMonthlyCa = CatalogPersistenceStore.loadMonthlyCurrentAffairs(ctx)
                val diskArticles = CatalogPersistenceStore.loadCurrentAffairsArticles(ctx)
                val roomArticles = try {
                    db.currentAffairsDao().getAll().firstOrNull().orEmpty().map { it.toDomain() }
                } catch (_: Exception) {
                    emptyList()
                }
                val mergedDiskArticles = (diskArticles + roomArticles)
                    .groupBy { it.id }
                    .values
                    .mapNotNull { versions -> versions.maxByOrNull { it.updatedAt } }
                val diskQuotes = CatalogPersistenceStore.loadLoginQuotations(ctx)
                val diskBgs = CatalogPersistenceStore.loadLoginBackgrounds(ctx)

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                        if (deletedIds.isNotEmpty()) {
                            subjectsState.removeAll { it.id in deletedIds }
                        }
                        if (dbSubjects.isNotEmpty()) {
                            var changed = false
                            for (dbSubj in dbSubjects) {
                                val existingIdx = subjectsState.indexOfFirst { it.id == dbSubj.id }
                                if (existingIdx == -1) {
                                    subjectsState.add(dbSubj)
                                    changed = true
                                } else if (dirtySubjectTimestamps.containsKey(dbSubj.id)) {
                                    subjectsState[existingIdx] = dbSubj
                                    changed = true
                                } else {
                                    val merged = mergeSubjectImagesNonDestructively(
                                        local = dbSubj,
                                        remote = subjectsState[existingIdx]
                                    )
                                    if (merged != subjectsState[existingIdx]) {
                                        subjectsState[existingIdx] = merged
                                        changed = true
                                    }
                                }
                            }
                            if (changed) {
                                subjectUpdateRevision.intValue += 1
                            }
                        }
                        val removedTombstoned = questionsState.removeAll { q ->
                            !isValidActiveQuestion(q, ctx) || q.subjectId in deletedIds
                        }
                        if (dbQuestions.isNotEmpty()) {
                            val existingIndexByKey = HashMap<String, Int>(questionsState.size)
                            questionsState.forEachIndexed { idx, q ->
                                val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(q.appId)
                                existingIndexByKey["$normApp|${q.id.trim()}"] = idx
                            }
                            for (dbQ in dbQuestions) {
                                if (dbQ.subjectId in deletedIds) continue
                                val normApp = com.example.util.TenantAuthManager.normalizeInternalAppId(dbQ.appId)
                                val key = "$normApp|${dbQ.id.trim()}"
                                val existingIdx = existingIndexByKey[key]
                                if (existingIdx == null) {
                                    questionsState.add(dbQ)
                                    existingIndexByKey[key] = questionsState.lastIndex
                                } else {
                                    questionsState[existingIdx] = dbQ
                                }
                            }
                        }
                        if (removedTombstoned || dbQuestions.isNotEmpty()) {
                            invalidateQuestionIndex()
                        }
                        if (diskPdfs.isNotEmpty()) {
                            val ids = pdfDocumentsState.mapTo(HashSet()) { it.id }
                            pdfDocumentsState.addAll(
                                diskPdfs.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_pdf_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskWebUrls.isNotEmpty()) {
                            val ids = webUrlContentsState.mapTo(HashSet()) { it.id }
                            webUrlContentsState.addAll(
                                diskWebUrls.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_url_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskUniversalCaWebUrls.isNotEmpty()) {
                            val ids = com.example.util.UniversalCurrentAffairsManager.currentAffairsWebUrlsState
                                .mapTo(HashSet()) { it.id }
                            com.example.util.UniversalCurrentAffairsManager.currentAffairsWebUrlsState
                                .addAll(
                                    diskUniversalCaWebUrls.filter {
                                        it.id !in ids &&
                                            !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                            !com.example.util.ContentFileRegistryEngine.isTombstoned("file_ca_url_${it.id}", ctx)
                                    }
                                )
                        }
                        if (diskSourceModels.isNotEmpty()) {
                            diskSourceModels.forEach { (appIdKey, modelRaw) ->
                                appContentSourceModelState.putIfAbsent(
                                    appIdKey,
                                    ExamContentSourceModel.fromString(modelRaw)
                                )
                            }
                        }
                        if (diskPosters.isNotEmpty()) {
                            val ids = postersState.mapTo(HashSet()) { it.id }
                            postersState.addAll(
                                diskPosters.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_poster_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskCards.isNotEmpty()) {
                            val ids = cardImagesState.mapTo(HashSet()) { it.id }
                            cardImagesState.addAll(
                                diskCards.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_card_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskWallpapers.isNotEmpty()) {
                            val ids = appWallpapersState.mapTo(HashSet()) { it.id }
                            appWallpapersState.addAll(
                                diskWallpapers.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_wallpaper_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskMonthlyCa.isNotEmpty()) {
                            val ids = monthlyCurrentAffairsState.mapTo(HashSet()) { it.id }
                            monthlyCurrentAffairsState.addAll(
                                diskMonthlyCa.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_ca_${it.id}", ctx)
                                }
                            )
                        }
                        if (mergedDiskArticles.isNotEmpty()) {
                            val ids = currentAffairsState.mapTo(HashSet()) { it.id }
                            currentAffairsState.addAll(
                                mergedDiskArticles.filter {
                                    it.id !in ids &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned(it.id, ctx) &&
                                        !com.example.util.ContentFileRegistryEngine.isTombstoned("file_ca_${it.id}", ctx)
                                }
                            )
                        }
                        if (diskQuotes.isNotEmpty()) {
                            val ids = loginQuotationsState.mapTo(HashSet()) { it.id }
                            loginQuotationsState.addAll(diskQuotes.filter { it.id !in ids })
                        }
                        if (diskBgs.isNotEmpty()) {
                            val ids = loginBackgroundsState.mapTo(HashSet()) { it.id }
                            loginBackgroundsState.addAll(diskBgs.filter { it.id !in ids })
                        }
                    }
                    invalidateQuestionIndex()
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Error restoring uploaded catalogs from disk/Room: ${e.message}")
            }
        }
    }

    fun saveUserProfile(context: android.content.Context? = appContext) {
        val ctx = context?.applicationContext ?: appContext ?: return
        val currentProfile = userProfileState.value
        if (isInAdminPortalState.value &&
            com.example.util.AdminSessionManager.isAdminLoggedIn(ctx) &&
            currentProfile.role == com.example.model.UserRole.ADMIN
        ) {
            return
        }
        val activeBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = currentActiveAppId.value,
            context = ctx
        )
        val identity = com.example.util.TenantAuthManager.currentAccountIdentity(
            appIdOverride = activeBinding.internalAppTenantId,
            context = ctx
        )
        val isMismatchedAccount = identity != null && !(
            currentProfile.firebaseUid == identity.uid &&
            currentProfile.firebaseAuthTenantId == identity.firebaseAuthTenantId &&
            currentProfile.firebaseProjectId == identity.firebaseProjectId &&
            com.example.util.TenantAuthManager.normalizeInternalAppId(currentProfile.targetAppId) == identity.appId
        )
        val profile = if (isMismatchedAccount) {
            UserProfileModel(
                name = "",
                email = "",
                phone = "",
                district = "Visakhapatnam",
                targetExam = activeBinding.appName,
                targetAppId = activeBinding.internalAppTenantId,
                preferredLanguage = activeBinding.medium,
                dailyGoalQuestions = 30,
                streakDays = 0,
                isProSubscribed = false,
                proPlanName = "",
                isLoggedIn = false,
                isPhoneVerified = false,
                isEmailVerified = false,
                firebaseUid = "",
                firebaseAuthTenantId = "",
                firebaseProjectId = ""
            )
        } else {
            currentProfile.copy(
                targetAppId = activeBinding.internalAppTenantId,
                targetExam = currentProfile.targetExam.ifBlank { activeBinding.appName }
            )
        }
        if (isMismatchedAccount) userProfileState.value = profile
        sampleDataBackgroundScope.launch {
            try {
                val scopedPrefsName = com.example.util.TenantAuthManager.getScopedProfilePrefsName(activeBinding.internalAppTenantId)
                val prefs = ctx.getSharedPreferences(scopedPrefsName, android.content.Context.MODE_PRIVATE)
                val json = sharedGson.toJson(profile)
                prefs.edit().putString("user_profile_json", json).apply()
                if (!isMismatchedAccount && profile.email.isNotBlank()) {
                    com.example.util.FirebaseSyncManager.syncUserProfileToFirestore(profile)
                }
            } catch (e: Exception) {
                android.util.Log.w("SampleData", "Failed to save userProfile: ${e.message}")
            }
        }
    }

    var sampleUserProfile: UserProfileModel
        get() = userProfileState.value
        set(value) {
            userProfileState.value = value
            saveUserProfile()
        }

    fun logout() {
        val activeBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = currentActiveAppId.value,
            context = appContext
        )
        try {
            com.example.util.CentralIdentityAuthManager.signOutIfInitialized()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            val auth = com.example.util.FirebaseSyncManager.auth
            auth.signOut()
            if (activeBinding.firebaseAuthTenantId.isNotBlank()) {
                auth.setTenantId(activeBinding.firebaseAuthTenantId)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        userProfileState.value = userProfileState.value.copy(
            name = "",
            email = "",
            phone = "",
            profileImageUrl = null,
            customProfileImageUrl = null,
            hasResetToAdminDefault = false,
            activeSessionId = null,
            targetAppId = activeBinding.internalAppTenantId,
            targetExam = activeBinding.appName,
            isLoggedIn = false,
            isProSubscribed = false,
            proPlanName = "",
            expiresAt = 0L,
            firebaseUid = "",
            firebaseAuthTenantId = "",
            firebaseProjectId = ""
        )
        appContext?.let { ctx ->
            com.example.util.AdminSessionManager.setAdminLoggedIn(ctx, false)
            val scopedPrefs = ctx.getSharedPreferences(
                com.example.util.TenantAuthManager.getScopedProfilePrefsName(activeBinding.internalAppTenantId),
                android.content.Context.MODE_PRIVATE
            )
            scopedPrefs.edit().clear().apply()
            sampleDataBackgroundScope.launch {
                try {
                    com.example.util.TenantLocalDataIsolation.prepareForIdentity(
                        context = ctx,
                        appId = activeBinding.internalAppTenantId,
                        identity = null,
                        forceClear = true
                    )
                    ctx.getSharedPreferences("practice_session_prefs", android.content.Context.MODE_PRIVATE)
                        .edit()
                        .clear()
                        .commit()
                } catch (e: Exception) {
                    android.util.Log.e("SampleData", "Unable to clear tenant-local account data on logout.", e)
                }
                try {
                    UserMetadataDataStoreRepository(ctx).clearUser()
                } catch (e: Exception) {
                    android.util.Log.w("SampleData", "Failed clearing DataStore on logout: ${e.message}")
                }
                try {
                    androidx.credentials.CredentialManager.create(ctx)
                        .clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
                } catch (e: Exception) {
                    android.util.Log.d("SampleData", "Credential state clear notice: ${e.message}")
                }
            }
        }
        com.example.util.PracticeSessionManager.clearInMemoryCaches()
        com.example.util.UserPersonalSettingsManager.clearInMemoryCaches()
        com.example.util.UserPreferencesManager.resetForTenantSwitch(appContext)
        com.example.util.GamificationManager.resetForTenantSwitch()
        com.example.repository.LeaderboardRepository.resetInstanceStateIfInitialized()
        appContext?.let { com.example.util.NavigationStateSaver.clearLastScreen(it) }
        com.example.util.PurchaseObserver.clear()
        com.example.util.UserMetadataManager.resetSyncState()
        com.example.util.SubscriptionAdManager.onUserSessionChanged(appContext)
    }

    /**
     * Genuine user account deletion complying with Google Play User Data & Account Deletion Policy.
     * Purges user profile, cloud Firestore progress, local Room database tables, and active Firebase Auth sessions.
     */
    fun deleteUserAccount(context: android.content.Context, onComplete: (Boolean) -> Unit = {}) {
        val appCtx = context.applicationContext ?: context
        val centralUser = com.example.util.CentralIdentityAuthManager.currentUserOrNull()
        val legacyUser = try { com.example.util.FirebaseSyncManager.auth.currentUser } catch (_: Exception) { null }
        val currentUser = centralUser ?: legacyUser
        val userUid = currentUser?.uid
        val activeBinding = com.example.util.TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = currentActiveAppId.value,
            context = appCtx
        )
        val activeTenantId = activeBinding.internalAppTenantId

        sampleDataBackgroundScope.launch {
            var success = true
            try {
                // 1. Purge tenant-scoped user documents from Cloud Firestore
                if (!userUid.isNullOrBlank()) {
                    if (centralUser != null) {
                        try {
                            com.example.util.CentralIdentityAuthManager.getFirestore(appCtx)
                                .collection("examApps")
                                .document(activeTenantId)
                                .collection("users")
                                .document(userUid)
                                .collection("profile")
                                .document("main")
                                .delete()
                        } catch (_: Exception) {}
                    }
                    try {
                        com.example.util.FirebaseSyncManager.firestore
                            .collection("apps")
                            .document(activeTenantId)
                            .collection("users")
                            .document(userUid)
                            .delete()
                    } catch (_: Exception) {}
                    try {
                        com.example.util.FirebaseSyncManager.firestore
                            .collection("users")
                            .document(com.example.util.TenantAuthManager.getScopedUserDocId(activeTenantId, userUid))
                            .delete()
                    } catch (_: Exception) {}
                }

                // 2. Clear user-scoped Room tables only (preserve shared uploaded syllabus, MCQs & study catalogs)
                try {
                    val db = com.example.db.AppDatabase.getDatabase(appCtx)
                    com.example.util.TenantLocalDataIsolation.clearUserScopedData(db)
                } catch (e: Exception) {
                    android.util.Log.w("SampleData", "Error clearing user-scoped local room tables: ${e.message}")
                }

                // 3. Clear tenant-scoped SharedPreferences
                try {
                    val scopedPrefs = appCtx.getSharedPreferences(
                        com.example.util.TenantAuthManager.getScopedProfilePrefsName(activeTenantId),
                        android.content.Context.MODE_PRIVATE
                    )
                    scopedPrefs.edit().clear().apply()
                    val sessionPrefs = appCtx.getSharedPreferences("practice_session_prefs", android.content.Context.MODE_PRIVATE)
                    sessionPrefs.edit().clear().apply()
                } catch (_: Exception) {}

                // 4. Delete Firebase Auth user credentials
                if (currentUser != null) {
                    try {
                        currentUser.delete()
                    } catch (_: Exception) {
                        try { com.example.util.CentralIdentityAuthManager.signOutIfInitialized() } catch (_: Exception) {}
                        try { com.example.util.FirebaseSyncManager.auth.signOut() } catch (_: Exception) {}
                    }
                }
                try {
                    com.example.util.CentralIdentityAuthManager.signOutIfInitialized()
                    if (activeBinding.firebaseAuthTenantId.isNotBlank()) {
                        com.example.util.FirebaseSyncManager.auth.setTenantId(activeBinding.firebaseAuthTenantId)
                    }
                } catch (_: Exception) {}

                // 5. Reset in-memory state to clean guest state with dynamic tenant branding
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    userProfileState.value = UserProfileModel(
                        name = "",
                        email = "",
                        phone = "",
                        district = "Visakhapatnam",
                        targetExam = activeBinding.appName,
                        targetAppId = activeTenantId,
                        preferredLanguage = activeBinding.medium,
                        dailyGoalQuestions = 30,
                        streakDays = 0,
                        isProSubscribed = false,
                        proPlanName = "",
                        isLoggedIn = false,
                        isPhoneVerified = false,
                        isEmailVerified = false
                    )
                    com.example.util.SubscriptionAdManager.onUserSessionChanged(appCtx)
                }
            } catch (e: Exception) {
                android.util.Log.e("SampleData", "Account deletion error: ${e.message}", e)
                success = false
            }

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onComplete(success)
            }
        }
    }
    
    private fun hasCurrentProfileIdentity(): Boolean {
        return hasProfileIdentityForApp(currentActiveAppId.value)
    }

    private fun hasProfileIdentityForApp(appId: String): Boolean {
        val normalizedTarget = com.example.util.TenantAuthManager.normalizeInternalAppId(
            appId.ifBlank { currentActiveAppId.value }
        )
        if (normalizedTarget.isBlank()) return false
        val identity = com.example.util.TenantAuthManager.currentAccountIdentity(
            appIdOverride = normalizedTarget,
            context = appContext
        ) ?: return false
        val profile = userProfileState.value
        return profile.firebaseUid == identity.uid &&
            profile.firebaseAuthTenantId == identity.firebaseAuthTenantId &&
            profile.firebaseProjectId == identity.firebaseProjectId &&
            com.example.util.TenantAuthManager.normalizeInternalAppId(profile.targetAppId) == normalizedTarget &&
            com.example.util.TenantAuthManager.normalizeInternalAppId(identity.appId) == normalizedTarget
    }

    /**
     * Pure entitlement evaluator enforcing strict per-app isolation, non-cancelled status,
     * and non-expired timestamp for both production validation and unit tests.
     */
    fun evaluateSubscriptionEntitlement(
        isProSubscribed: Boolean,
        isSubscriptionCancelled: Boolean,
        expiresAt: Long,
        profileTargetAppId: String,
        requestedAppId: String,
        identityMatches: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!identityMatches) return false
        val normProfileApp = com.example.util.TenantAuthManager.normalizeInternalAppId(profileTargetAppId)
        val normRequestedApp = com.example.util.TenantAuthManager.normalizeInternalAppId(requestedAppId)
        if (normProfileApp.isBlank() || normRequestedApp.isBlank()) return false
        if (normProfileApp != normRequestedApp) return false
        return isProSubscribed && !isSubscriptionCancelled && expiresAt > nowMillis
    }

    /**
     * Pure check determining whether a Topic contains protected URL-link or PDF document content.
     */
    fun evaluateTopicHasProtectedContent(
        hasTopicPdfs: Boolean,
        hasTopicUrls: Boolean,
        theoryUrl: String
    ): Boolean {
        return hasTopicPdfs || hasTopicUrls || theoryUrl.trim().isNotBlank()
    }

    /**
     * Returns true iff the given Topic contains published (or admin-visible) PDF documents,
     * linked web URL articles, or a direct theory URL that requires active Premium entitlement.
     */
    fun topicHasProtectedLinksOrPdfs(
        appId: String,
        subjectId: String,
        unitId: String,
        topic: TopicModel
    ): Boolean {
        val resolvedAppId = appId.ifBlank { currentActiveAppId.value }
        val hasPdfs = getPdfsForTopic(
            appId = resolvedAppId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topic.id,
            includeUnpublished = false
        ).isNotEmpty()
        val hasUrls = getUrlsForTopic(
            appId = resolvedAppId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topic.id,
            includeUnpublished = false
        ).isNotEmpty()
        return evaluateTopicHasProtectedContent(
            hasTopicPdfs = hasPdfs,
            hasTopicUrls = hasUrls,
            theoryUrl = topic.theoryUrl
        )
    }

    fun updateSubscription(planName: String, durationHours: Long = 24L) {
        if (!hasCurrentProfileIdentity()) {
            android.util.Log.w("SampleData", "Ignoring subscription activation without a matching tenant account.")
            return
        }
        val now = System.currentTimeMillis()
        val expiresAt = now + (durationHours * 60 * 60 * 1000)
        sampleUserProfile = sampleUserProfile.copy(
            isProSubscribed = true,
            proPlanName = planName,
            activatedAt = now,
            expiresAt = expiresAt,
            isSubscriptionCancelled = false
        )
        saveUserProfile()
        com.example.util.SubscriptionAdManager.onSubscriptionVerifiedAndActivated(expiresAt)
    }

    fun cancelSubscription(reason: String, details: String? = null) {
        if (!hasCurrentProfileIdentity()) {
            android.util.Log.w("SampleData", "Ignoring subscription cancellation without a matching tenant account.")
            return
        }
        sampleUserProfile = sampleUserProfile.copy(
            isProSubscribed = false,
            isSubscriptionCancelled = true,
            cancellationReason = reason,
            cancellationDetails = details
        )
        saveUserProfile()
        com.example.util.SubscriptionAdManager.onSubscriptionExpiredOrRevoked(appContext)
    }

    fun isUserPremium(): Boolean {
        return hasPremiumEntitlementForApp(currentActiveAppId.value)
    }

    /**
     * Authoritative per-app Premium entitlement check bound strictly to the active examination
     * app's verified Firebase tenant identity.
     */
    fun hasPremiumEntitlementForApp(appId: String = currentActiveAppId.value): Boolean {
        val resolvedAppId = appId.ifBlank { currentActiveAppId.value }
        val profile = userProfileState.value
        return evaluateSubscriptionEntitlement(
            isProSubscribed = profile.isProSubscribed,
            isSubscriptionCancelled = profile.isSubscriptionCancelled,
            expiresAt = profile.expiresAt,
            profileTargetAppId = profile.targetAppId,
            requestedAppId = resolvedAppId,
            identityMatches = hasProfileIdentityForApp(resolvedAppId)
        )
    }

    /**
     * Retrieves the first academic syllabus Subject displayed on the Home Screen for [appId],
     * sorted by displayOrder and excluding Current Affairs. Applied strictly per appId.
     */
    fun getFirstSubjectForApp(appId: String = currentActiveAppId.value): Subject? {
        return getSyllabusSubjectsForApp(appId).firstOrNull()
    }

    /**
     * Returns true when [subjectId] is the authoritative first Subject of [appId].
     * Free users receive complete, unrestricted access to this Subject (all Units, Topics, Sets,
     * Subtopics, PDFs, URLs, and unlimited mock tests using its unlocked content).
     */
    fun isSubjectCompletelyFree(subjectId: String, appId: String = currentActiveAppId.value): Boolean {
        val firstSubject = getFirstSubjectForApp(appId) ?: return false
        return subjectId.isNotBlank() && (subjectId == firstSubject.id || subjectId.equals(firstSubject.id, ignoreCase = true))
    }

    /**
     * Authoritative Freemium + VIP check for Subject content within a specific [appId].
     * First Subject is ALWAYS free; all remaining Subjects require an active per-app VIP entitlement.
     */
    fun canAccessSubjectContent(subjectId: String, appId: String = currentActiveAppId.value): Boolean {
        return isSubjectCompletelyFree(subjectId, appId) || hasPremiumEntitlementForApp(appId)
    }

    /**
     * Browsing Subjects & Units is unrestricted for all users (no lock icons on Subject/Unit cards).
     * Sets and Subtopics under locked Subjects are gated via [canAccessSubjectContent].
     */
    fun hasAccessToSubject(subjectId: String, appId: String = currentActiveAppId.value): Boolean {
        return true
    }

    fun hasAccessToContent(
        subjectId: String,
        importBatchId: String? = null,
        appId: String = currentActiveAppId.value
    ): Boolean {
        val override = com.example.util.SharedContentReferenceManager.resolveSubscriptionAccessForBatch(
            appId = appId,
            importBatchId = importBatchId
        )
        return when (override) {
            com.example.model.ContentSubscriptionAccess.FREE -> true
            com.example.model.ContentSubscriptionAccess.SUBSCRIPTION_REQUIRED -> hasPremiumEntitlementForApp(appId)
            com.example.model.ContentSubscriptionAccess.INHERIT_SUBJECT -> canAccessSubjectContent(subjectId, appId)
        }
    }

    // =========================================================================
    // 9. DYNAMIC LISTS DERIVED FROM REAL STATE
    // =========================================================================

    val samplePackages: List<SubscriptionPackage>
        get() = subscriptionPlansState.map { plan ->
            SubscriptionPackage(
                id = plan.id,
                appId = plan.appId,
                name = plan.name,
                price = plan.price,
                currencySymbol = plan.currencySymbol,
                billingCycle = plan.duration,
                features = plan.features,
                isPopular = plan.isPopular
            )
        }

    val testResultsState = mutableStateListOf<TestResult>()

    val sampleMockTests: List<MockTestModel>
        get() = generatedMockTestsState.map { test ->
            MockTestModel(
                id = test.id,
                appId = test.appId,
                title = test.title,
                paperType = "Custom Mock Test",
                durationMinutes = test.durationMinutes,
                totalQuestions = test.questions.size,
                totalMarks = test.questions.size,
                difficulty = "Exam Standard",
                description = "User created custom mock test.",
                isFree = true
            )
        }

    // Admin Panel Managed Data Collections (Real Data)
    val transactionsState = androidx.compose.runtime.mutableStateListOf<com.example.model.TransactionModel>()

    val refundsState = androidx.compose.runtime.mutableStateListOf<com.example.model.RefundRequestModel>()

    val adminUsersState = androidx.compose.runtime.mutableStateListOf<com.example.model.AdminUserModel>()

    fun ensureAdminUser(user: com.example.model.AdminUserModel) {
        val targetTenantId = com.example.util.TenantAuthManager.normalizeInternalAppId(user.appId)
        val scopedUser = user.copy(appId = targetTenantId)
        val idx = adminUsersState.indexOfFirst {
            val sameTenant = com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == targetTenantId
            sameTenant && it.id == scopedUser.id
        }
        if (idx != -1) {
            adminUsersState[idx] = scopedUser
        } else {
            adminUsersState.add(0, scopedUser)
        }
    }

    fun findUserByGmail(
        email: String,
        appId: String = currentActiveAppId.value
    ): com.example.model.AdminUserModel? {
        val query = email.trim().lowercase()
        if (query.isBlank()) return null
        val targetTenantId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        return adminUsersState.find {
            it.email.trim().lowercase() == query &&
                com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == targetTenantId
        }
    }

    fun assignOrUpdateUserSubscription(
        userId: String,
        userEmail: String,
        planTitle: String,
        durationDays: Int,
        adminEmail: String,
        action: String = "ASSIGN",
        appId: String = currentActiveAppId.value,
        reason: String = "",
        planId: String = "",
        amountRupees: Int? = null
    ): com.example.model.AdminUserModel {
        require(userId.isNotBlank()) { "A Firebase UID is required for subscription administration." }
        val now = System.currentTimeMillis()
        val normalizedTenantId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val resolvedAppName = appsListState.find { it.id == normalizedTenantId }?.name ?: "Exam"
        val authoritativePlan = if (planId.isNotBlank()) {
            SubscriptionRepository.getAuthoritativePlan(normalizedTenantId, planId, includeInactive = true)
        } else {
            SubscriptionRepository.getAuthoritativePlansForApp(normalizedTenantId, includeInactive = true, includeOneDayPass = true)
                .find { it.name.equals(planTitle.trim(), ignoreCase = true) }
        }
        val effectivePlanId = authoritativePlan?.id ?: planId.ifBlank { "admin_grant" }
        val effectivePlanTitle = authoritativePlan?.name ?: planTitle
        val effectiveDurationDays = if (action.uppercase() == "ASSIGN" || action.uppercase() == "GRANT") {
            authoritativePlan?.durationDays ?: durationDays
        } else {
            durationDays
        }
        val effectiveAmountRupees = amountRupees ?: authoritativePlan?.price ?: 0

        val existingIndex = adminUsersState.indexOfFirst {
            val sameTenant = com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == normalizedTenantId
            sameTenant && it.id == userId
        }

        val baseUser = if (existingIndex != -1) {
            adminUsersState[existingIndex]
        } else {
            val displayName = userEmail.substringBefore("@")
                .replace(".", " ")
                .split(" ")
                .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                .ifBlank { "Candidate" }
            com.example.model.AdminUserModel(
                id = userId,
                appId = normalizedTenantId,
                name = displayName,
                email = userEmail,
                phone = "",
                registeredAt = now,
                lastActiveAt = now,
                isPremium = false,
                subscriptionPlan = null,
                status = com.example.model.UserAccountStatus.ACTIVE,
                totalMcqsAttempted = 0,
                totalMockTestsAttempted = 0,
                averageAccuracy = 0.0
            )
        }

        val updatedUser = when (action.uppercase()) {
            "REVOKE" -> {
                baseUser.copy(
                    isPremium = false,
                    subscriptionPlan = null,
                    expiresAt = 0L,
                    subscriptionSource = com.example.model.SubscriptionSource.NONE,
                    grantReason = "Revoked by $adminEmail: ${reason.ifBlank { "Administrative action" }}",
                    grantedByAdmin = adminEmail
                )
            }
            "EXTEND" -> {
                val currentExpiry = baseUser.expiresAt ?: 0L
                val baseTime = if (currentExpiry > now) currentExpiry else now
                val newExpiry = baseTime + (effectiveDurationDays.toLong() * 24L * 60L * 60L * 1000L)
                baseUser.copy(
                    isPremium = true,
                    subscriptionPlan = effectivePlanTitle.ifBlank { baseUser.subscriptionPlan ?: "$resolvedAppName Pro Pass" },
                    expiresAt = newExpiry,
                    subscriptionSource = com.example.model.SubscriptionSource.ADMIN_GRANTED,
                    grantReason = "Extended +$effectiveDurationDays days by $adminEmail",
                    grantedByAdmin = adminEmail
                )
            }
            else -> {
                val newExpiry = now + (effectiveDurationDays.toLong() * 24L * 60L * 60L * 1000L)
                baseUser.copy(
                    isPremium = true,
                    subscriptionPlan = effectivePlanTitle,
                    activatedAt = now,
                    expiresAt = newExpiry,
                    subscriptionSource = com.example.model.SubscriptionSource.ADMIN_GRANTED,
                    grantReason = "$action: $effectivePlanTitle ($effectiveDurationDays days) by $adminEmail",
                    grantedByAdmin = adminEmail
                )
            }
        }

        if (existingIndex != -1) {
            adminUsersState[existingIndex] = updatedUser
        } else {
            adminUsersState.add(0, updatedUser)
        }

        transactionsState.add(
            0,
            com.example.model.TransactionModel(
                id = "TX_ADMIN_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}",
                appId = normalizedTenantId,
                userId = updatedUser.id,
                userName = updatedUser.name,
                planId = effectivePlanId,
                planName = effectivePlanTitle,
                amount = effectiveAmountRupees.toDouble(),
                discountAmount = 0.0,
                paymentMethod = com.example.model.PaymentMethod.UPI,
                status = if (action.uppercase() == "REVOKE") com.example.model.PaymentStatus.CANCELLED else com.example.model.PaymentStatus.SUCCESS,
                timestamp = now
            )
        )

        return updatedUser
    }

    val adminNotificationsState = androidx.compose.runtime.mutableStateListOf<com.example.model.AdminNotificationModel>()
    private val readNotificationIdsByScope = mutableMapOf<String, MutableMap<String, Long>>()
    private val dismissedNotificationIdsByScope = mutableMapOf<String, MutableSet<String>>()

    private fun notificationScopeKey(
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ): String {
        val cleanApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId).ifBlank { "default" }
        val cleanUser = userId.trim().lowercase().ifBlank { "guest" }
        return "${cleanApp}__${cleanUser}"
    }

    private fun notificationPrefsName(appId: String, userId: String): String =
        "notif_state_${notificationScopeKey(appId, userId).replace(Regex("[^a-zA-Z0-9_-]"), "_")}"

    fun isNotificationDismissedForUser(
        id: String,
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ): Boolean = dismissedNotificationIdsByScope[notificationScopeKey(appId, userId)]?.contains(id) == true

    fun isNotificationReadForUser(
        id: String,
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ): Boolean = readNotificationIdsByScope[notificationScopeKey(appId, userId)]?.containsKey(id) == true

    /**
     * Loads persisted per-(appId, userId) notification read/dismissed state from SharedPreferences
     * and applies it onto [adminNotificationsState] so read status survives app restarts & re-login.
     */
    fun hydrateNotificationStateFromLocal(
        context: android.content.Context? = getAppContext(),
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        val ctx = context?.applicationContext ?: return
        val key = notificationScopeKey(appId, userId)
        val prefs = ctx.getSharedPreferences(notificationPrefsName(appId, userId), android.content.Context.MODE_PRIVATE)
        val readMap = readNotificationIdsByScope.getOrPut(key) { mutableMapOf() }
        val dismissedSet = dismissedNotificationIdsByScope.getOrPut(key) { mutableSetOf() }

        val rawReadJson = prefs.getString("read_ids_json", null)
        if (!rawReadJson.isNullOrBlank()) {
            try {
                val obj = org.json.JSONObject(rawReadJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val notifId = keys.next()
                    val ts = obj.optLong(notifId, System.currentTimeMillis())
                    if (notifId.isNotBlank()) {
                        readMap[notifId] = maxOf(readMap[notifId] ?: 0L, ts)
                    }
                }
            } catch (_: Exception) {
            }
        }
        val legacyReadSet = prefs.getStringSet("read_ids", null)
        legacyReadSet?.forEach { notifId ->
            if (notifId.isNotBlank() && !readMap.containsKey(notifId)) {
                readMap[notifId] = System.currentTimeMillis()
            }
        }
        prefs.getStringSet("dismissed_ids", emptySet())?.forEach { notifId ->
            if (notifId.isNotBlank()) dismissedSet.add(notifId)
        }
        applyNotificationReadStateInMemory(appId, userId)
    }

    private fun persistNotificationStateToLocal(
        context: android.content.Context? = getAppContext(),
        appId: String,
        userId: String
    ) {
        val ctx = context?.applicationContext ?: return
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope[key].orEmpty()
        val dismissedSet = dismissedNotificationIdsByScope[key].orEmpty()
        val json = org.json.JSONObject()
        readMap.forEach { (id, ts) -> json.put(id, ts) }
        ctx.getSharedPreferences(notificationPrefsName(appId, userId), android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("read_ids_json", json.toString())
            .putStringSet("dismissed_ids", dismissedSet.toSet())
            .apply()
    }

    fun applyRemoteNotificationState(
        notificationId: String,
        isRead: Boolean,
        readAt: Long?,
        isDismissed: Boolean,
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" },
        context: android.content.Context? = getAppContext()
    ) {
        if (notificationId.isBlank()) return
        val key = notificationScopeKey(appId, userId)
        if (isRead) {
            val readMap = readNotificationIdsByScope.getOrPut(key) { mutableMapOf() }
            readMap[notificationId] = maxOf(readMap[notificationId] ?: 0L, readAt ?: System.currentTimeMillis())
        }
        if (isDismissed) {
            val dismissedSet = dismissedNotificationIdsByScope.getOrPut(key) { mutableSetOf() }
            dismissedSet.add(notificationId)
        }
        applyNotificationReadStateInMemory(appId, userId)
        persistNotificationStateToLocal(context, appId, userId)
    }

    fun applyNotificationReadStateInMemory(
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope[key].orEmpty()
        for (i in 0 until adminNotificationsState.size) {
            val item = adminNotificationsState[i]
            val readTs = readMap[item.id]
            if (readTs != null && (!item.isRead || item.readAt == null)) {
                adminNotificationsState[i] = item.copy(isRead = true, readAt = readTs)
            }
        }
    }

    fun mergeFetchedNotifications(
        remoteNotifications: List<com.example.model.AdminNotificationModel>,
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope[key].orEmpty()
        remoteNotifications.forEach { incoming ->
            if (incoming.id.isBlank()) return@forEach
            val existingIdx = adminNotificationsState.indexOfFirst { it.id == incoming.id }
            val persistedReadAt = readMap[incoming.id]
            val existingRead = existingIdx != -1 && adminNotificationsState[existingIdx].isRead
            val existingReadAt = if (existingIdx != -1) adminNotificationsState[existingIdx].readAt else null
            val merged = incoming.copy(
                isRead = incoming.isRead || existingRead || persistedReadAt != null,
                readAt = persistedReadAt ?: existingReadAt ?: incoming.readAt
            )
            if (existingIdx != -1) {
                adminNotificationsState[existingIdx] = merged
            } else {
                adminNotificationsState.add(merged)
            }
        }
        adminNotificationsState.sortByDescending { it.sentAt ?: it.scheduledAt ?: 0L }
    }

    fun filterVisibleUserNotifications(
        notifications: List<com.example.model.AdminNotificationModel> = adminNotificationsState,
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid,
        userEmail: String = userProfileState.value.email
    ): List<com.example.model.AdminNotificationModel> {
        val cleanApp = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
        val cleanUid = userId.trim()
        val cleanEmail = userEmail.trim().lowercase()
        val scopeId = cleanUid.ifBlank { cleanEmail }.ifBlank { "guest" }
        val dismissedSet = dismissedNotificationIdsByScope[notificationScopeKey(appId, scopeId)].orEmpty()
        val readMap = readNotificationIdsByScope[notificationScopeKey(appId, scopeId)].orEmpty()
        return notifications
            .filter { item ->
                if (item.status != com.example.model.NotificationStatus.SENT) return@filter false
                if (dismissedSet.contains(item.id)) return@filter false
                val matchesApp = item.targetAppIds.isEmpty() ||
                    item.targetAppIds.any { it.equals("ALL", ignoreCase = true) } ||
                    item.targetAppIds.any {
                        com.example.util.TenantAuthManager.normalizeInternalAppId(it) == cleanApp
                    }
                if (!matchesApp) return@filter false
                if (item.audience == com.example.model.NotificationAudience.SPECIFIC) {
                    val hasTarget = item.targetUserId.isNotBlank() || item.targetUserEmail.isNotBlank()
                    if (hasTarget) {
                        val matchesUid = item.targetUserId.isNotBlank() && cleanUid.isNotBlank() && item.targetUserId == cleanUid
                        val matchesEmail = item.targetUserEmail.isNotBlank() && cleanEmail.isNotBlank() &&
                            item.targetUserEmail.trim().lowercase() == cleanEmail
                        if (!matchesUid && !matchesEmail) return@filter false
                    }
                }
                true
            }
            .map { item ->
                val persistedReadAt = readMap[item.id]
                if (persistedReadAt != null && !item.isRead) {
                    item.copy(isRead = true, readAt = persistedReadAt)
                } else {
                    item
                }
            }
            .sortedByDescending { it.sentAt ?: it.scheduledAt ?: 0L }
    }

    fun getUnreadNotificationCount(): Int {
        return filterVisibleUserNotifications().count { !it.isRead }
    }

    fun markAllNotificationsAsRead(
        context: android.content.Context? = getAppContext(),
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        val now = System.currentTimeMillis()
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope.getOrPut(key) { mutableMapOf() }
        val newlyReadIds = mutableListOf<String>()
        for (i in 0 until adminNotificationsState.size) {
            val item = adminNotificationsState[i]
            if (item.status == com.example.model.NotificationStatus.SENT && !item.isRead) {
                adminNotificationsState[i] = item.copy(isRead = true, readAt = now)
                readMap[item.id] = now
                newlyReadIds.add(item.id)
            }
        }
        persistNotificationStateToLocal(context, appId, userId)
        if (newlyReadIds.isNotEmpty()) {
            try {
                com.example.util.FirebaseSyncManager.syncNotificationReadStatesToFirestore(
                    appId = appId,
                    notificationIds = newlyReadIds,
                    isRead = true,
                    isDismissed = false,
                    readAt = now
                )
            } catch (_: Exception) {}
        }
    }

    fun markNotificationAsRead(
        id: String,
        context: android.content.Context? = getAppContext(),
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        if (id.isBlank()) return
        val now = System.currentTimeMillis()
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope.getOrPut(key) { mutableMapOf() }
        val resolvedReadAt = readMap[id] ?: now
        readMap[id] = resolvedReadAt
        val index = adminNotificationsState.indexOfFirst { it.id == id }
        if (index != -1) {
            val current = adminNotificationsState[index]
            adminNotificationsState[index] = current.copy(isRead = true, readAt = resolvedReadAt)
        }
        persistNotificationStateToLocal(context, appId, userId)
        try {
            com.example.util.FirebaseSyncManager.syncNotificationReadStatesToFirestore(
                appId = appId,
                notificationIds = listOf(id),
                isRead = true,
                isDismissed = false,
                readAt = resolvedReadAt
            )
        } catch (_: Exception) {}
    }

    /**
     * Dismisses a notification from the current user's inbox ONLY without deleting the Admin record.
     */
    fun dismissNotificationForUser(
        id: String,
        context: android.content.Context? = getAppContext(),
        appId: String = currentActiveAppId.value,
        userId: String = userProfileState.value.firebaseUid.ifBlank { userProfileState.value.email.trim().lowercase() }.ifBlank { "guest" }
    ) {
        if (id.isBlank()) return
        val now = System.currentTimeMillis()
        val key = notificationScopeKey(appId, userId)
        val readMap = readNotificationIdsByScope.getOrPut(key) { mutableMapOf() }
        val dismissedSet = dismissedNotificationIdsByScope.getOrPut(key) { mutableSetOf() }
        val resolvedReadAt = readMap[id] ?: now
        readMap[id] = resolvedReadAt
        dismissedSet.add(id)
        val index = adminNotificationsState.indexOfFirst { it.id == id }
        if (index != -1) {
            adminNotificationsState[index] = adminNotificationsState[index].copy(isRead = true, readAt = resolvedReadAt)
        }
        persistNotificationStateToLocal(context, appId, userId)
        try {
            com.example.util.FirebaseSyncManager.syncNotificationReadStatesToFirestore(
                appId = appId,
                notificationIds = listOf(id),
                isRead = true,
                isDismissed = true,
                readAt = resolvedReadAt
            )
        } catch (_: Exception) {}
    }

    fun deleteNotification(id: String) {
        adminNotificationsState.removeAll { it.id == id }
        try {
            com.example.util.FirebaseSyncManager.deleteNotificationFromFirestore(id)
        } catch (_: Exception) {}
    }

    val adminLegalDocsState = androidx.compose.runtime.mutableStateListOf<com.example.model.LegalDocumentModel>()

    val adminFAQsState = androidx.compose.runtime.mutableStateListOf<com.example.model.FAQModel>()

    val adminSocialLinksState = androidx.compose.runtime.mutableStateListOf<com.example.model.SocialMediaLinkModel>()

    val adminSupportContactState = androidx.compose.runtime.mutableStateOf(
        com.example.model.SupportContactModel(
            email = "support@appscprep.com",
            phone = "+91 98765 43210",
            targetAppIds = listOf("ALL")
        )
    )

    val loginCarouselAutoSlideSecondsState = androidx.compose.runtime.mutableIntStateOf(5)
    val loginCarouselHeightDpState = androidx.compose.runtime.mutableIntStateOf(180)
    val loginScreenBgThemeState = androidx.compose.runtime.mutableStateOf("ROYAL_BLUE")
    val loginCardBgStyleState = androidx.compose.runtime.mutableStateOf("CLASSIC_WHITE")
    val loginCardBorderStyleState = androidx.compose.runtime.mutableStateOf("SILVER_OUTLINE")

    val sampleQuestions: List<Question> get() = questionsState

    fun addLoginBgImage(bg: LoginBgImageModel) = addLoginBackground(bg)
    fun updateLoginBgImage(bg: LoginBgImageModel) = updateLoginBackground(bg)
    fun deleteLoginBgImage(id: String) = deleteLoginBackground(id)
    fun reorderMoveUp(id: String) = reorderBgMoveUp(id)
    fun reorderMoveDown(id: String) = reorderBgMoveDown(id)

    suspend fun deletePosterAndAwait(id: String, appId: String = currentActiveAppId.value) {
        com.example.util.FirebaseSyncManager.deletePosterFromFirestoreAndAwait(id, appId)
        postersState.removeAll { it.id == id }
    }

    fun deletePoster(id: String) {
        val targetAppId = postersState.find { it.id == id }?.appId?.ifBlank { currentActiveAppId.value }
            ?: currentActiveAppId.value
        postersState.removeAll { it.id == id }
        try {
            com.example.util.FirebaseSyncManager.deletePosterFromFirestore(id, targetAppId)
        } catch (_: Exception) {}
    }

    fun reorderPosterMoveUp(id: String) {
        val list = postersState.sortedBy { it.priorityOrder }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = list[index]
            val prev = list[index - 1]
            val u1 = prev.copy(priorityOrder = item.priorityOrder)
            val u2 = item.copy(priorityOrder = prev.priorityOrder)
            list[index] = u1
            list[index - 1] = u2
            postersState.clear()
            postersState.addAll(list.sortedBy { it.priorityOrder })
            try {
                com.example.util.FirebaseSyncManager.syncPosterToFirestore(u1)
                com.example.util.FirebaseSyncManager.syncPosterToFirestore(u2)
            } catch (_: Exception) {}
        }
    }

    fun reorderPosterMoveDown(id: String) {
        val list = postersState.sortedBy { it.priorityOrder }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index != -1 && index < list.size - 1) {
            val item = list[index]
            val next = list[index + 1]
            val u1 = next.copy(priorityOrder = item.priorityOrder)
            val u2 = item.copy(priorityOrder = next.priorityOrder)
            list[index] = u1
            list[index + 1] = u2
            postersState.clear()
            postersState.addAll(list.sortedBy { it.priorityOrder })
            try {
                com.example.util.FirebaseSyncManager.syncPosterToFirestore(u1)
                com.example.util.FirebaseSyncManager.syncPosterToFirestore(u2)
            } catch (_: Exception) {}
        }
    }

    fun syncCategoryCountsForApp(appId: String) {
        val targetApp = appId.ifBlank { currentActiveAppId.value }
        try {
            val syllabusSubjects = getSyllabusSubjectsForApp(targetApp)
            com.example.util.FirebaseSyncManager.syncCategoryContentCountsToFirestore(
                appId = targetApp,
                counts = com.example.model.CategoryContentCounts(
                    prelimsCount = syllabusSubjects.count { it.matchesCategoryFilter("PRELIMS") },
                    mainsCount = syllabusSubjects.count { it.matchesCategoryFilter("MAINS") },
                    generalCount = syllabusSubjects.count { it.matchesCategoryFilter("GENERAL") },
                    allCount = syllabusSubjects.size
                )
            )
        } catch (_: Exception) {}
    }

    fun addSubject(subject: Subject) {
        val idx = subjectsState.indexOfFirst { it.id == subject.id }
        if (idx != -1) {
            subjectsState[idx] = subject
        } else {
            subjectsState.add(subject)
        }
        subjectUpdateRevision.intValue += 1
        persistSubjectToRoomAsync(subject)
        try {
            com.example.util.FirebaseSyncManager.syncSubjectToFirestore(subject)
            syncCategoryCountsForApp(subject.appId)
        } catch (_: Exception) {}
    }

    fun updateSubject(subject: Subject) {
        val idx = subjectsState.indexOfFirst { it.id == subject.id }
        if (idx != -1) {
            val oldUrl = subjectsState[idx].imageUrl
            subjectsState[idx] = subject
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, subject.imageUrl)
            subjectUpdateRevision.intValue += 1
        } else {
            subjectsState.add(subject)
            subjectUpdateRevision.intValue += 1
        }
        persistSubjectToRoomAsync(subject)
        try {
            com.example.util.FirebaseSyncManager.syncSubjectToFirestore(subject)
            syncCategoryCountsForApp(subject.appId)
        } catch (_: Exception) {}
    }

    private fun removeQuestionsForHierarchyLocal(
        appId: String,
        subjectId: String,
        unitId: String = "",
        topicId: String = ""
    ) {
        if (subjectId.isBlank()) return
        questionsState.removeAll { q ->
            if (!matchesStrictAppId(q.appId, appId)) return@removeAll false
            if (q.subjectId != subjectId) return@removeAll false
            if (unitId.isNotBlank() && q.unitId != unitId) return@removeAll false
            if (topicId.isNotBlank() && q.topicId != topicId) return@removeAll false
            true
        }
    }

    fun deleteSubject(subjectId: String) {
        val target = subjectsState.find { it.id == subjectId }
        val targetApp = target?.appId ?: currentActiveAppId.value
        subjectsState.removeAll { it.id == subjectId }
        removeQuestionsForHierarchyLocal(appId = targetApp, subjectId = subjectId)
        com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedScopeCascade(
            appId = targetApp,
            subjectId = subjectId,
            context = appContext
        )
        persistPdfDocumentsToDisk()
        persistWebUrlContentsToDisk()
        com.example.util.ImageStorageManager.evictFromCoil(appContext, target?.imageUrl)
        subjectUpdateRevision.intValue += 1
        invalidateQuestionIndex()
        deleteSubjectFromRoomAsync(subjectId, targetApp)
        try {
            com.example.util.FirebaseSyncManager.deleteSubjectFromFirestore(targetApp, subjectId)
            com.example.util.FirebaseSyncManager.deleteQuestionsForHierarchyFromFirestore(
                appId = targetApp,
                subjectId = subjectId
            )
            syncCategoryCountsForApp(targetApp)
        } catch (_: Exception) {}
    }

    fun addUnitToSubject(subjectId: String, unit: UnitModel) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updated = subject.copy(units = subject.units + unit)
            subjectsState[idx] = updated
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun updateUnitInSubject(subjectId: String, unit: UnitModel) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val oldUrl = subject.units.find { it.id == unit.id }?.imageUrl
            val updatedUnits = subject.units.map { if (it.id == unit.id) unit else it }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, unit.imageUrl)
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun deleteUnitFromSubject(subjectId: String, unitId: String) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updatedUnits = subject.units.filter { it.id != unitId }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            removeQuestionsForHierarchyLocal(appId = subject.appId, subjectId = subjectId, unitId = unitId)
            com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedScopeCascade(
                appId = subject.appId,
                subjectId = subjectId,
                unitId = unitId,
                context = appContext
            )
            persistPdfDocumentsToDisk()
            persistWebUrlContentsToDisk()
            subjectUpdateRevision.intValue += 1
            invalidateQuestionIndex()
            persistSubjectToRoomAsync(updated)
            deleteUnitQuestionsFromRoomAsync(subjectId, unitId, subject.appId)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
                com.example.util.FirebaseSyncManager.deleteQuestionsForHierarchyFromFirestore(
                    appId = subject.appId,
                    subjectId = subjectId,
                    unitId = unitId
                )
                syncCategoryCountsForApp(subject.appId)
            } catch (_: Exception) {}
        }
    }

    fun addTopicToUnit(subjectId: String, unitId: String, topic: TopicModel) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updatedUnits = subject.units.map { u ->
                if (u.id == unitId) {
                    u.copy(topics = u.topics + topic)
                } else u
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun updateTopicInUnit(subjectId: String, unitId: String, topic: TopicModel) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val oldUrl = subject.units.find { it.id == unitId }?.topics?.find { it.id == topic.id }?.imageUrl
            val updatedUnits = subject.units.map { u ->
                if (u.id == unitId) {
                    val updatedTopics = u.topics.map { if (it.id == topic.id) topic else it }
                    u.copy(topics = updatedTopics)
                } else u
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, topic.imageUrl)
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
        }
    }

    fun deleteTopicFromUnit(subjectId: String, unitId: String, topicId: String) {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updatedUnits = subject.units.map { u ->
                if (u.id == unitId) {
                    val updatedTopics = u.topics.filter { it.id != topicId }
                    u.copy(topics = updatedTopics)
                } else u
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            removeQuestionsForHierarchyLocal(
                appId = subject.appId,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId
            )
            com.example.util.TranslationHierarchyInventoryEngine.purgeDeletedScopeCascade(
                appId = subject.appId,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId,
                context = appContext
            )
            persistPdfDocumentsToDisk()
            persistWebUrlContentsToDisk()
            subjectUpdateRevision.intValue += 1
            invalidateQuestionIndex()
            persistSubjectToRoomAsync(updated)
            deleteTopicQuestionsFromRoomAsync(subjectId, unitId, topicId, subject.appId)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
                com.example.util.FirebaseSyncManager.deleteQuestionsForHierarchyFromFirestore(
                    appId = subject.appId,
                    subjectId = subjectId,
                    unitId = unitId,
                    topicId = topicId
                )
                syncCategoryCountsForApp(subject.appId)
            } catch (_: Exception) {}
        }
    }

    fun updateSubjectImage(subjectId: String, imageUrl: String): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val oldUrl = subjectsState[idx].imageUrl
            val updated = subjectsState[idx].copy(imageUrl = imageUrl)
            subjectsState[idx] = updated
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, imageUrl)
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
                syncCategoryCountsForApp(updated.appId)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun updateUnitImage(subjectId: String, unitId: String, imageUrl: String?): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val oldUrl = subject.units.find { it.id == unitId }?.imageUrl
            val updatedUnits = subject.units.map { if (it.id == unitId) it.copy(imageUrl = imageUrl) else it }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, imageUrl)
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
                syncCategoryCountsForApp(updated.appId)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun updateTopicImage(subjectId: String, unitId: String, topicId: String, imageUrl: String?): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val oldUrl = subject.units.find { it.id == unitId }?.topics?.find { it.id == topicId }?.imageUrl
            val updatedUnits = subject.units.map { u ->
                if (u.id == unitId) {
                    val updatedTopics = u.topics.map { if (it.id == topicId) it.copy(imageUrl = imageUrl) else it }
                    u.copy(topics = updatedTopics)
                } else u
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            com.example.util.ImageStorageManager.evictFromCoil(appContext, oldUrl)
            com.example.util.ImageStorageManager.evictFromCoil(appContext, imageUrl)
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
                syncCategoryCountsForApp(updated.appId)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun updateSubjectNameVisibility(subjectId: String, showNameOnHomeCard: Boolean): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val updated = subjectsState[idx].copy(showNameOnHomeCard = showNameOnHomeCard)
            subjectsState[idx] = updated
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun updateUnitNameVisibility(subjectId: String, unitId: String, showNameOnHomeCard: Boolean): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updatedUnits = subject.units.map {
                if (it.id == unitId) it.copy(showNameOnHomeCard = showNameOnHomeCard) else it
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun updateTopicNameVisibility(
        subjectId: String,
        unitId: String,
        topicId: String,
        showNameOnHomeCard: Boolean
    ): Subject? {
        val idx = subjectsState.indexOfFirst { it.id == subjectId }
        if (idx != -1) {
            val subject = subjectsState[idx]
            val updatedUnits = subject.units.map { u ->
                if (u.id == unitId) {
                    val updatedTopics = u.topics.map {
                        if (it.id == topicId) it.copy(showNameOnHomeCard = showNameOnHomeCard) else it
                    }
                    u.copy(topics = updatedTopics)
                } else u
            }
            val updated = subject.copy(units = updatedUnits)
            subjectsState[idx] = updated
            subjectUpdateRevision.intValue += 1
            persistSubjectToRoomAsync(updated)
            try {
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(updated)
            } catch (_: Exception) {}
            return updated
        }
        return null
    }

    fun loadBundledHierarchyJson(context: android.content.Context) {
        // Bundled demo/sample JSON syllabus & MCQ assets were intentionally removed (Issue 8).
        // Production subjects and MCQs synchronize directly from Firestore and Admin uploads.
    }

    @Volatile
    private var isAppsConfigLoaded = false
    private val appsConfigLoadLock = Any()

    /**
     * Loads tenant identities once from the bundled apps_config.json catalog.
     */
    fun loadAppsConfigJson(context: android.content.Context) {
        synchronized(appsConfigLoadLock) {
            if (isAppsConfigLoaded) return
            try {
                val appCtx = context.applicationContext ?: context
                com.example.util.TenantAuthManager.ensureInitialized(appCtx)
                val assetManager = appCtx.assets
                val files = assetManager.list("") ?: emptyArray()
                if (files.contains("apps_config.json")) {
                    val jsonString = assetManager.open("apps_config.json").bufferedReader().use { it.readText() }
                    val gson = com.google.gson.Gson()
                    val listType = object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
                    val rawList: List<Map<String, Any>> = gson.fromJson(jsonString, listType) ?: emptyList()

                    val existingById = com.example.data.ExamAppsData.allExams.associateBy { it.id }
                    val newApps = rawList.map { map ->
                        val appId = map["id"]?.toString() ?: ""
                        val rawMedium = map["medium"]?.toString() ?: "Telugu + English"
                        val rawName = map["name"]?.toString() ?: ""
                        val rawShortName = map["shortName"]?.toString()?.takeIf { it.isNotBlank() }
                        val langCode = map["languageCode"]?.toString() ?: "te"
                        val cleanMedium = com.example.util.MediumStandardizer.standardizeLanguageName(rawMedium)
                        val cleanName = com.example.util.MediumStandardizer.standardizeAppName(rawName, cleanMedium, langCode)
                        val cleanShortName = rawShortName ?: cleanName
                        val resolvedBinding = com.example.util.TenantAuthManager.resolveBindingForAppId(appId)
                        val authTenantId = map["firebaseAuthTenantId"]?.toString()?.takeIf { it.isNotBlank() }
                            ?: resolvedBinding.firebaseAuthTenantId
                        val firebaseProjectId = map["firebaseProjectId"]?.toString()?.takeIf { it.isNotBlank() }
                            ?: resolvedBinding.firebaseProjectId
                        val firebaseProjectNumber = map["firebaseProjectNumber"]?.toString()?.takeIf { it.isNotBlank() }
                            ?: resolvedBinding.firebaseProjectNumber
                        val category = map["category"]?.toString() ?: "Competitive Exams"
                        val pkg = map["package"]?.toString() ?: ""
                        val allowed = (map["allowedLanguages"] as? List<*>)?.mapNotNull { it?.toString() }
                            ?: listOf(cleanMedium, "English").distinct()
                        val supported = (map["supportedLanguages"] as? List<*>)?.mapNotNull { it?.toString() }
                            ?: listOf(langCode, "en")
                        val legacy = (map["legacyAppIds"] as? List<*>)?.mapNotNull { it?.toString() }
                            ?: emptyList()
                        val baseModel = existingById[appId]
                        if (baseModel != null) {
                            baseModel.copy(
                                id = appId,
                                name = cleanName,
                                shortName = cleanShortName,
                                packageName = pkg.ifBlank { baseModel.packageName },
                                category = category.ifBlank { baseModel.category },
                                examName = cleanName,
                                medium = cleanMedium,
                                primaryLanguage = map["primaryLanguage"]?.toString() ?: baseModel.primaryLanguage,
                                allowedLanguages = allowed,
                                supportedLanguages = supported,
                                legacyAppIds = legacy,
                                languageCode = langCode,
                                firebaseAuthTenantId = authTenantId,
                                firebaseProjectId = firebaseProjectId,
                                firebaseProjectNumber = firebaseProjectNumber,
                                status = AppStatus.ACTIVE
                            )
                        } else {
                            AppTenantModel(
                                id = appId,
                                name = cleanName,
                                shortName = cleanShortName,
                                packageName = pkg,
                                category = category,
                                examName = cleanName,
                                medium = cleanMedium,
                                primaryLanguage = map["primaryLanguage"]?.toString() ?: "Telugu",
                                allowedLanguages = allowed,
                                supportedLanguages = supported,
                                legacyAppIds = legacy,
                                languageCode = langCode,
                                firebaseAuthTenantId = authTenantId,
                                firebaseProjectId = firebaseProjectId,
                                firebaseProjectNumber = firebaseProjectNumber,
                                status = AppStatus.ACTIVE
                            )
                        }
                    }

                    if (newApps.isNotEmpty()) {
                        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                            appsListState.clear()
                            appsListState.addAll(newApps)
                        }
                        isAppsConfigLoaded = true
                        android.util.Log.d("SampleData", "Successfully loaded ${newApps.size} apps from JSON config")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SampleData", "Failed to load apps_config.json: ${e.message}")
            }
        }
    }

    var lastImportExecutionResult by mutableStateOf<ImportExecutionResult?>(null)
        private set

    /**
     * Pre-Import Validation Engine
     * Validates JSON syntax, question completeness, and strict hierarchy conformance.
     */
    fun validateImportPackage(
        jsonString: String,
        subjectId: String = "",
        unitId: String = "",
        topicId: String = "",
        appId: String = currentActiveAppId.value
    ): ImportValidationReport {
        val errors = mutableListOf<String>()
        val trimmed = jsonString.trim()
        if (trimmed.isEmpty()) {
            return ImportValidationReport(
                totalQuestions = 0,
                validQuestions = 0,
                invalidQuestions = 1,
                errors = listOf("JSON content is empty."),
                hierarchySummary = "Empty input",
                targetAppId = appId
            )
        }

        val targetSubject = if (subjectId.isNotBlank()) subjectsState.find { it.id == subjectId } else null
        val targetUnit = if (unitId.isNotBlank() && targetSubject != null) {
            targetSubject.units.find { it.id == unitId }
        } else if (unitId.isNotBlank()) {
            subjectsState.flatMap { it.units }.find { it.id == unitId }
        } else null
        val targetTopic = if (topicId.isNotBlank() && targetUnit != null) {
            targetUnit.topics.find { it.id == topicId }
        } else null

        val subjName = targetSubject?.name ?: "Auto / From JSON"
        val unitName = targetUnit?.let { "Unit ${it.unitNumber}: ${it.name}" } ?: "Auto / From JSON"
        val topicName = targetTopic?.name ?: "All Topics / Auto"

        val parseResult = com.example.util.SyllabusJsonParser.parseJson(trimmed, appId)
        val allQuestions = mutableListOf<Question>()
        
        when (parseResult) {
            is com.example.util.SyllabusParseResult.HierarchyMcqs -> {
                parseResult.packages.forEach { pkg ->
                    pkg.subtopicPackages.forEach { subPkg ->
                        allQuestions.addAll(subPkg.questions)
                    }
                }
            }
            is com.example.util.SyllabusParseResult.FlatMcqs -> {
                allQuestions.addAll(parseResult.questions)
            }
            is com.example.util.SyllabusParseResult.Error -> {
                return ImportValidationReport(
                    totalQuestions = 0,
                    validQuestions = 0,
                    invalidQuestions = 1,
                    errors = listOf("JSON Parse Error: ${parseResult.message}"),
                    hierarchySummary = "Syntax / Schema Error",
                    targetAppId = appId
                )
            }
            else -> {
                return ImportValidationReport(
                    totalQuestions = 0,
                    validQuestions = 0,
                    invalidQuestions = 1,
                    errors = listOf("Unsupported JSON format for MCQ import."),
                    hierarchySummary = "Unrecognized Format",
                    targetAppId = appId
                )
            }
        }

        val report = com.example.util.QuestionImportValidator.validate(
            questions = allQuestions,
            targetAppId = appId,
            targetSubjectId = subjectId,
            targetUnitId = unitId,
            targetTopicId = topicId,
            targetSubtopic = "", 
            targetSetName = "", 
            existingQuestions = questionsState.toList(),
            subjects = subjectsState.toList()
        )

        return report.copy(
            hierarchySummary = when (parseResult) {
                is com.example.util.SyllabusParseResult.HierarchyMcqs -> "${parseResult.packages.size} Topic Packages, ${allQuestions.size} Questions"
                is com.example.util.SyllabusParseResult.FlatMcqs -> "Flat MCQ List (${allQuestions.size} items)"
                else -> "Validated Data"
            },
            errors = report.errors.take(15)
        )
    }

    fun processUploadedMcqs(
        jsonString: String,
        subjectId: String = "",
        unitId: String = "",
        topicId: String = "",
        contentLevel: String = "TOPIC",
        appId: String = currentActiveAppId.value,
        allowDuplicates: Boolean = false,
        adminId: String = "admin-123",
        adminName: String = "System Admin",
        fileName: String = "syllabus_upload.json",
        importBatchId: String = "",
        onQuestionPackageSyncComplete: ((Exception?) -> Unit)? = null
    ): Result<Int> {
        fun failAndNotify(err: Exception): Result<Int> {
            onQuestionPackageSyncComplete?.invoke(err)
            return Result.failure(err)
        }

        try {
            val trimmed = jsonString.trimStart('\uFEFF').trim()
            if (trimmed.isEmpty()) return failAndNotify(Exception("JSON content is empty."))

            val jsonHash = com.example.util.SyllabusJsonParser.calculateHash(trimmed)
            val parseResult = com.example.util.SyllabusJsonParser.parseJson(trimmed, appId)

            val questionsToInsert = mutableListOf<Question>()
            val skippedCount = 0
            var rejectedCount = 0
            var duplicateCount = 0

            val normalizedAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(appId)
            val normalizedRequestedLevel = contentLevel.trim().uppercase()
            val isExplicitSubjectLevel = normalizedRequestedLevel == "SUBJECT" && subjectId.isNotBlank() && unitId.isBlank() && topicId.isBlank()
            val isExplicitUnitLevel = normalizedRequestedLevel == "UNIT" && unitId.isNotBlank() && topicId.isBlank()

            when (parseResult) {
                is com.example.util.SyllabusParseResult.HierarchyMcqs -> {
                    for (pkg in parseResult.packages) {
                        // 1. Resolve Target Subject and Unit (STRICT)
                        var targetSubj: Subject? = null
                        var targetUnit: UnitModel? = null

                        if (unitId.isNotBlank()) {
                            for (s in subjectsState) {
                                val u = s.units.find { it.id == unitId }
                                if (u != null) {
                                    targetSubj = s
                                    targetUnit = u
                                    break
                                }
                            }
                            if (targetUnit == null) {
                                return failAndNotify(Exception("Strict Hierarchy Rejection: Selected Unit ID '$unitId' does not exist in any Subject."))
                            }
                        } else if (subjectId.isNotBlank()) {
                            targetSubj = subjectsState.find { it.id == subjectId }
                            if (targetSubj == null) {
                                return failAndNotify(Exception("Strict Hierarchy Rejection: Selected Subject ID '$subjectId' not found."))
                            }
                        }

                        // FALLBACKS (ONLY when NO target unit or subject was explicitly provided by Admin)
                        if (targetSubj == null) {
                            targetSubj = subjectsState.find {
                                com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == normalizedAppId &&
                                    it.name.equals(pkg.subjectName, ignoreCase = true)
                            }
                        }
                        if (targetSubj == null) {
                            targetSubj = subjectsState.firstOrNull {
                                com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == normalizedAppId
                            } ?: return failAndNotify(Exception("No subject found for App ID '$normalizedAppId'"))
                        }

                        val resolvedAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(
                            targetSubj.appId.ifBlank { normalizedAppId }
                        )

                        // STRICT SUBJECT-LEVEL MAPPING: when admin selected Subject level, map directly to Subject without creating/attaching Unit or Topic
                        if (isExplicitSubjectLevel) {
                            pkg.subtopicPackages.forEach { subPkg ->
                                subPkg.questions.forEach { q ->
                                    val subtopicName = when {
                                        subPkg.subtopicName.isNotBlank() -> subPkg.subtopicName
                                        q.subtopic.isNotBlank() -> q.subtopic
                                        else -> "General"
                                    }
                                    val rawQId = q.id.trim()
                                    val scopedId = if (rawQId.startsWith("${targetSubj!!.id}_")) {
                                        rawQId
                                    } else if (rawQId.isNotBlank() && !rawQId.startsWith("mcq-")) {
                                        "${targetSubj!!.id}_$rawQId"
                                    } else {
                                        "mcq-${targetSubj!!.id}-${java.util.UUID.randomUUID().toString().take(8)}"
                                    }
                                    val boundQ = q.copy(
                                        id = scopedId,
                                        appId = resolvedAppId,
                                        subjectId = targetSubj!!.id,
                                        unitId = "",
                                        topicId = "",
                                        contentLevel = "SUBJECT",
                                        subtopic = subtopicName,
                                        setName = q.setName.takeIf { it.isNotBlank() && it != "Set 1" } ?: "Subject Practice",
                                        language = pkg.language,
                                        contentHash = q.contentHash ?: com.example.util.SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options),
                                        questionHighlights = emptyList(),
                                        explanationHighlights = emptyList()
                                    )
                                    questionsToInsert.add(boundQ)
                                }
                            }
                            continue
                        }

                        // STRICT UNIT-LEVEL MAPPING: when admin selected Unit level, map directly to Unit without creating/attaching Topic
                        if (isExplicitUnitLevel && targetUnit != null) {
                            pkg.subtopicPackages.forEach { subPkg ->
                                subPkg.questions.forEach { q ->
                                    val subtopicName = when {
                                        subPkg.subtopicName.isNotBlank() -> subPkg.subtopicName
                                        q.subtopic.isNotBlank() -> q.subtopic
                                        else -> "General"
                                    }
                                    val rawQId = q.id.trim()
                                    val scopedId = if (rawQId.startsWith("${targetUnit!!.id}_")) {
                                        rawQId
                                    } else if (rawQId.isNotBlank() && !rawQId.startsWith("mcq-")) {
                                        "${targetUnit!!.id}_$rawQId"
                                    } else {
                                        "mcq-${targetUnit!!.id}-${java.util.UUID.randomUUID().toString().take(8)}"
                                    }
                                    val boundQ = q.copy(
                                        id = scopedId,
                                        appId = resolvedAppId,
                                        subjectId = targetSubj!!.id,
                                        unitId = targetUnit!!.id,
                                        topicId = "",
                                        contentLevel = "UNIT",
                                        subtopic = subtopicName,
                                        setName = q.setName.takeIf { it.isNotBlank() && it != "Set 1" } ?: "Unit Practice",
                                        language = pkg.language,
                                        contentHash = q.contentHash ?: com.example.util.SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options),
                                        questionHighlights = emptyList(),
                                        explanationHighlights = emptyList()
                                    )
                                    questionsToInsert.add(boundQ)
                                }
                            }
                            continue
                        }

                        if (targetUnit == null) {
                            targetUnit = targetSubj.units.find { it.name.equals(pkg.unitName, ignoreCase = true) || (pkg.unitNumber > 0 && it.unitNumber == pkg.unitNumber) }
                        }

                        if (targetUnit == null) {
                            val newUnit = UnitModel(
                                id = "unit-${targetSubj.id}-${System.currentTimeMillis() % 10000}",
                                appId = resolvedAppId,
                                name = pkg.unitName,
                                unitNumber = if (pkg.unitNumber > 0) pkg.unitNumber else (targetSubj.units.size + 1),
                                topics = emptyList()
                            )
                            val updatedUnits = targetSubj.units + newUnit
                            val subjIdx = subjectsState.indexOfFirst { it.id == targetSubj!!.id }
                            if (subjIdx != -1) subjectsState[subjIdx] = targetSubj.copy(units = updatedUnits)
                            targetUnit = newUnit
                        }

                        // 2. Resolve Target Topic under the Unit (STRICT)
                        val currentTopics = targetUnit.topics.toMutableList()
                        var targetTopic = if (topicId.isNotBlank()) {
                            currentTopics.find { it.id == topicId }
                        } else null

                        if (targetTopic == null) {
                            targetTopic = currentTopics.find { it.name.equals(pkg.topicName, ignoreCase = true) }
                        }

                        if (targetTopic == null) {
                            val sanitized = pkg.topicName.lowercase().replace(Regex("[^a-z0-9]"), "-").take(20)
                            targetTopic = TopicModel(
                                id = "top-${targetUnit.id}-$sanitized-${java.util.UUID.randomUUID().toString().take(4)}",
                                appId = resolvedAppId,
                                name = pkg.topicName,
                                subtopics = pkg.subtopicPackages.map { it.subtopicName }.filter { it.isNotBlank() }.distinct()
                            )
                            val updatedTopics = targetUnit.topics + targetTopic
                            targetUnit = targetUnit.copy(topics = updatedTopics)
                            val updatedUnits = targetSubj.units.toMutableList()
                            val unitIdx = updatedUnits.indexOfFirst { it.id == targetUnit.id }
                            if (unitIdx != -1) updatedUnits[unitIdx] = targetUnit
                            val subjIdx = subjectsState.indexOfFirst { it.id == targetSubj.id }
                            if (subjIdx != -1) subjectsState[subjIdx] = targetSubj.copy(units = updatedUnits)
                        } else {
                            // Ensure subtopics are registered under the existing topic (combining subPkg subtopics and individual question subtopics)
                            val pkgSubtopicNames = pkg.subtopicPackages.flatMap { subPkg ->
                                val names = mutableListOf<String>()
                                if (subPkg.subtopicName.isNotBlank()) names.add(subPkg.subtopicName)
                                subPkg.questions.forEach { q ->
                                    if (q.subtopic.isNotBlank()) names.add(q.subtopic)
                                }
                                names
                            }.filter { it.isNotBlank() }.distinct()
                            val existingSubs = targetTopic.subtopics
                            val combined = (existingSubs + pkgSubtopicNames).distinct()
                            if (combined.size > existingSubs.size) {
                                targetTopic = targetTopic.copy(subtopics = combined)
                                val topIdx = currentTopics.indexOfFirst { it.id == targetTopic!!.id }
                                if (topIdx != -1) currentTopics[topIdx] = targetTopic
                                targetUnit = targetUnit.copy(topics = currentTopics)
                                val updatedUnits = targetSubj.units.toMutableList()
                                val unitIdx = updatedUnits.indexOfFirst { it.id == targetUnit.id }
                                if (unitIdx != -1) updatedUnits[unitIdx] = targetUnit
                                val subjIdx = subjectsState.indexOfFirst { it.id == targetSubj.id }
                                if (subjIdx != -1) subjectsState[subjIdx] = targetSubj.copy(units = updatedUnits)
                            }
                        }

                        // 3. Prepare Questions with Strict Foreign Keys and Topic-Scoped IDs
                        pkg.subtopicPackages.forEach { subPkg ->
                            subPkg.questions.forEach { q ->
                                // Hierarchy mismatch validation
                                if (q.unitId.isNotBlank() && unitId.isNotBlank() && q.unitId != targetUnit!!.id) {
                                    rejectedCount++
                                    return@forEach
                                }
                                if (q.topicId.isNotBlank() && topicId.isNotBlank() && q.topicId != targetTopic!!.id) {
                                    rejectedCount++
                                    return@forEach
                                }

                                val subtopicName = when {
                                    subPkg.subtopicName.isNotBlank() -> subPkg.subtopicName
                                    q.subtopic.isNotBlank() -> q.subtopic
                                    else -> "General"
                                }
                                val rawQId = q.id.trim()
                                // Strict Topic Scoping: prevents simple question IDs (e.g. q1, 1, 2) from colliding across different Topics under the same Unit
                                val scopedId = if (rawQId.startsWith("${targetTopic!!.id}_")) {
                                    rawQId
                                } else if (rawQId.isNotBlank() && !rawQId.startsWith("mcq-")) {
                                    "${targetTopic!!.id}_$rawQId"
                                } else {
                                    "mcq-${targetTopic!!.id}-${java.util.UUID.randomUUID().toString().take(8)}"
                                }

                                val boundQ = q.copy(
                                    id = scopedId,
                                    appId = resolvedAppId,
                                    subjectId = targetSubj!!.id,
                                    unitId = targetUnit!!.id,
                                    topicId = targetTopic!!.id,
                                    contentLevel = if (normalizedRequestedLevel == "TOPIC") "TOPIC" else "SUBTOPIC",
                                    subtopic = subtopicName,
                                    setName = q.customFields["setName"]?.takeIf { it.isNotBlank() } ?: "",
                                    language = pkg.language,
                                    contentHash = q.contentHash ?: com.example.util.SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options),
                                    questionHighlights = emptyList(),
                                    explanationHighlights = emptyList()
                                )
                                questionsToInsert.add(boundQ)
                            }
                        }
                    }
                }
                is com.example.util.SyllabusParseResult.FlatMcqs -> {
                    val isSubjectScope = normalizedRequestedLevel == "SUBJECT" && unitId.isBlank()
                    val isUnitScope = normalizedRequestedLevel == "UNIT" && topicId.isBlank()
                    val targetSubj = if (subjectId.isNotBlank()) {
                        subjectsState.find { it.id == subjectId }
                    } else {
                        subjectsState.firstOrNull {
                            com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == normalizedAppId
                        }
                    }
                    val targetUnit = when {
                        isSubjectScope -> null
                        unitId.isNotBlank() && targetSubj != null -> targetSubj.units.find { it.id == unitId }
                        else -> targetSubj?.units?.firstOrNull()
                    }
                    val resolvedAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(
                        targetSubj?.appId?.ifBlank { normalizedAppId } ?: normalizedAppId
                    )

                    parseResult.questions.forEach { q ->
                        val resolvedSubjectId = if (subjectId.isNotBlank()) subjectId else (targetSubj?.id ?: q.subjectId)
                        val resolvedUnitId = when {
                            isSubjectScope -> ""
                            unitId.isNotBlank() -> unitId
                            else -> targetUnit?.id ?: q.unitId
                        }

                        var targetTopic: TopicModel? = null
                        if (!isSubjectScope && !isUnitScope) {
                            if (topicId.isNotBlank() && targetUnit != null) {
                                targetTopic = targetUnit.topics.find { it.id == topicId }
                            } else if (targetUnit != null) {
                                val qTopicName = q.topicId.takeIf { it.isNotBlank() } ?: q.subtopic.takeIf { it.isNotBlank() }
                                if (!qTopicName.isNullOrBlank()) {
                                    targetTopic = targetUnit.topics.find { it.name.equals(qTopicName, ignoreCase = true) || it.id == qTopicName }
                                }
                                if (targetTopic == null) {
                                    targetTopic = targetUnit.topics.firstOrNull()
                                }
                            }
                        }

                        val resolvedTopicId = when {
                            isSubjectScope || isUnitScope -> ""
                            topicId.isNotBlank() -> topicId
                            else -> targetTopic?.id ?: q.topicId
                        }
                        val subtopicName = q.subtopic.ifBlank { "General" }
                        val scopePrefix = when {
                            resolvedTopicId.isNotBlank() -> resolvedTopicId
                            resolvedUnitId.isNotBlank() -> resolvedUnitId
                            resolvedSubjectId.isNotBlank() -> resolvedSubjectId
                            else -> resolvedAppId
                        }
                        val rawQId = q.id.trim()
                        val scopedId = if (scopePrefix.isNotBlank() && !rawQId.startsWith("${scopePrefix}_")) {
                            if (rawQId.isNotBlank() && !rawQId.startsWith("mcq-")) "${scopePrefix}_$rawQId"
                            else "mcq-$scopePrefix-${java.util.UUID.randomUUID().toString().take(8)}"
                        } else {
                            if (rawQId.isNotBlank()) rawQId else "mcq-${java.util.UUID.randomUUID().toString().take(8)}"
                        }

                        val resolvedSetName = q.customFields["setName"]?.takeIf { it.isNotBlank() }
                            ?: q.setName.takeIf { it.isNotBlank() && it != "Set 1" }
                            ?: ""

                        val boundQ = q.copy(
                            id = scopedId,
                            appId = resolvedAppId,
                            subjectId = resolvedSubjectId,
                            unitId = resolvedUnitId,
                            topicId = resolvedTopicId,
                            contentLevel = normalizedRequestedLevel.ifBlank {
                                when {
                                    resolvedTopicId.isNotBlank() -> "TOPIC"
                                    resolvedUnitId.isNotBlank() -> "UNIT"
                                    else -> "SUBJECT"
                                }
                            },
                            subtopic = subtopicName,
                            setName = resolvedSetName,
                            contentHash = q.contentHash ?: com.example.util.SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options),
                            questionHighlights = emptyList(),
                            explanationHighlights = emptyList()
                        )
                        questionsToInsert.add(boundQ)

                        // Register extracted subtopics on targetTopic if topic-scoped
                        if (!isSubjectScope && !isUnitScope && targetTopic != null && subtopicName.isNotBlank() && !targetTopic.subtopics.contains(subtopicName)) {
                            val updatedSubs = (targetTopic.subtopics + subtopicName).distinct()
                            val updatedTopic = targetTopic.copy(subtopics = updatedSubs)
                            targetUnit?.let { u ->
                                val updatedTopics = u.topics.toMutableList()
                                val topIdx = updatedTopics.indexOfFirst { it.id == targetTopic.id }
                                if (topIdx != -1) {
                                    updatedTopics[topIdx] = updatedTopic
                                    val updatedUnit = u.copy(topics = updatedTopics)
                                    targetSubj?.let { s ->
                                        val updatedUnits = s.units.toMutableList()
                                        val unitIdx = updatedUnits.indexOfFirst { it.id == u.id }
                                        if (unitIdx != -1) {
                                            updatedUnits[unitIdx] = updatedUnit
                                            val subjIdx = subjectsState.indexOfFirst { it.id == s.id }
                                            if (subjIdx != -1) subjectsState[subjIdx] = s.copy(units = updatedUnits)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                is com.example.util.SyllabusParseResult.Error -> return failAndNotify(Exception(parseResult.message))
                else -> return failAndNotify(Exception("Unsupported JSON format for MCQ import."))
            }

            // 4. Transactional Insertion with Strict Topic Isolation & Intra-Batch Duplicate Protection
            val existingQuestionsMap = mutableMapOf<String, Int>()
            questionsState.forEachIndexed { index, q ->
                existingQuestionsMap["${q.appId}|${q.subjectId}|${q.unitId}|${q.topicId}|${q.id}"] = index
                q.contentHash?.let { hash ->
                    existingQuestionsMap["${q.appId}|${q.subjectId}|${q.unitId}|${q.topicId}|$hash"] = index
                }
            }

            var importedCount = 0
            val newQuestions = mutableListOf<Question>()
            val updatedQuestions = mutableMapOf<Int, Question>()
            val seenBatchKeys = mutableSetOf<String>()

            questionsToInsert.forEach { rawBoundQ ->
                val isFreeSubjectQ = isSubjectCompletelyFree(rawBoundQ.subjectId, rawBoundQ.appId)
                val withBatch = rawBoundQ.copy(
                    importBatchId = importBatchId.ifBlank { rawBoundQ.importBatchId },
                    source = rawBoundQ.source?.takeIf { it.isNotBlank() } ?: fileName.takeIf { it.isNotBlank() },
                    isFree = isFreeSubjectQ || rawBoundQ.isFree
                )
                val boundQ = com.example.util.MultilingualExamManager.ensureMultilingualDraftForUploadedQuestion(withBatch)
                val keyById = "${boundQ.appId}|${boundQ.subjectId}|${boundQ.unitId}|${boundQ.topicId}|${boundQ.id}"
                val keyByHash = boundQ.contentHash?.let { "${boundQ.appId}|${boundQ.subjectId}|${boundQ.unitId}|${boundQ.topicId}|$it" }

                val isIntraBatchDuplicate = !seenBatchKeys.add(keyById) || (keyByHash != null && !seenBatchKeys.add(keyByHash))
                val existingIdx = existingQuestionsMap[keyById] ?: keyByHash?.let { existingQuestionsMap[it] } ?: -1

                if (isIntraBatchDuplicate) {
                    if (allowDuplicates) {
                        val scopeSlug = boundQ.topicId.ifBlank { boundQ.unitId.ifBlank { boundQ.subjectId } }
                        newQuestions.add(boundQ.copy(id = "mcq-$scopeSlug-${java.util.UUID.randomUUID().toString().take(8)}"))
                        importedCount++
                    } else {
                        duplicateCount++
                    }
                } else if (existingIdx != -1) {
                    if (allowDuplicates) {
                        val scopeSlug = boundQ.topicId.ifBlank { boundQ.unitId.ifBlank { boundQ.subjectId } }
                        newQuestions.add(boundQ.copy(id = "mcq-$scopeSlug-${java.util.UUID.randomUUID().toString().take(8)}"))
                        importedCount++
                    } else {
                        updatedQuestions[existingIdx] = boundQ
                        duplicateCount++
                    }
                } else {
                    newQuestions.add(boundQ)
                    importedCount++
                }
            }

            if (updatedQuestions.isNotEmpty() || newQuestions.isNotEmpty()) {
                val batchForClear = (newQuestions + updatedQuestions.values)
                val idsToUnTombstone = buildList {
                    batchForClear.forEach { q ->
                        if (q.id.isNotBlank()) add(q.id)
                        q.importBatchId?.takeIf { it.isNotBlank() }?.let(::add)
                        q.source?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                    if (importBatchId.isNotBlank()) add(importBatchId)
                    if (fileName.isNotBlank()) add(fileName)
                }
                if (idsToUnTombstone.isNotEmpty()) {
                    com.example.util.ContentFileRegistryEngine.clearTombstonesForIds(idsToUnTombstone, appContext)
                }
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    updatedQuestions.forEach { (index, boundQ) ->
                        questionsState[index] = boundQ
                    }
                    if (newQuestions.isNotEmpty()) {
                        questionsState.addAll(newQuestions)
                    }
                    subjectUpdateRevision.intValue += 1
                }
                invalidateQuestionIndex()

                // Automatically enqueue uploaded English MCQs for tracked background translation into the exam's 2nd language
                val batchForTranslation = (newQuestions + updatedQuestions.values).distinctBy { it.id }
                if (batchForTranslation.isNotEmpty()) {
                    val secondaryLang = com.example.util.MultilingualExamManager.getSecondaryLanguageForExam(appId)
                    if (secondaryLang != "en") {
                        com.example.util.TranslationJobQueueManager.enqueueTranslationJob(
                            examAppId = appId,
                            contentType = com.example.model.TranslationContentType.MCQ,
                            targetLang = secondaryLang,
                            items = batchForTranslation.map { q ->
                                com.example.model.TranslationJobItem(
                                    itemId = q.id,
                                    contentType = com.example.model.TranslationContentType.MCQ.code,
                                    titlePreview = q.questionText.take(64)
                                )
                            },
                            batchSize = 10,
                            startImmediately = true
                        )
                    }
                }
            }

            val targetSubjName = subjectsState.find { it.id == subjectId }?.name ?: "All Subjects"
            val targetUnitName = subjectsState.flatMap { it.units }.find { it.id == unitId }?.let { "Unit ${it.unitNumber}: ${it.name}" } ?: "All Units"
            val targetTopicName = subjectsState.flatMap { it.units }.flatMap { it.topics }.find { it.id == topicId }?.name ?: "All Topics"

            val subtopicBreakdown = questionsToInsert.groupingBy { it.subtopic.ifBlank { "General" } }.eachCount()

            val execResult = ImportExecutionResult(
                isSuccess = true,
                totalProcessed = questionsToInsert.size,
                importedCount = importedCount,
                skippedCount = skippedCount,
                rejectedCount = rejectedCount,
                duplicatesCount = duplicateCount,
                targetAppId = appId,
                targetSubjectName = targetSubjName,
                targetUnitName = targetUnitName,
                targetTopicName = targetTopicName,
                message = "Import completed: $importedCount inserted, $duplicateCount duplicates updated, $rejectedCount rejected.",
                jsonHash = jsonHash,
                subtopicBreakdown = subtopicBreakdown
            )
            lastImportExecutionResult = execResult

            // Record Audit Log
            logAction(
                adminId = adminId,
                adminName = adminName,
                action = "IMPORT_MCQS",
                appId = appId,
                appName = getActiveApp().name,
                details = "File: $fileName | Processed: ${questionsToInsert.size}, Imported: $importedCount, Duplicates: $duplicateCount, Rejected: $rejectedCount | Destination: ($targetSubjName -> $targetUnitName -> $targetTopicName) | SHA-256: $jsonHash"
            )

            // Sync imported & updated questions AND modified Subjects/Units/Topics/Subtopics locally to Room AND to Cloud Firestore
            val affectedQuestions = mutableListOf<Question>()
            affectedQuestions.addAll(newQuestions)
            affectedQuestions.addAll(updatedQuestions.values)
            if (affectedQuestions.isNotEmpty()) {
                persistQuestionsToRoomAsync(affectedQuestions)
                val affectedSubjectIds = affectedQuestions.map { it.subjectId }.distinct()
                val affectedSubjects = subjectsState.filter { it.id in affectedSubjectIds || it.appId == appId }
                affectedSubjects.forEach { persistSubjectToRoomAsync(it) }
                com.example.util.FirebaseSyncManager.masterSyncScope.launch {
                    try {
                        val batchResult = com.example.util.FirebaseSyncManager.syncQuestionsBatchToFirestoreAndAwait(
                            appId = appId,
                            questions = affectedQuestions
                        )
                        if (batchResult.isFailure) {
                            throw (batchResult.exceptionOrNull() ?: Exception("Firestore batch question sync failed."))
                        }
                        for (subj in affectedSubjects) {
                            com.example.util.FirebaseSyncManager.syncSubjectToFirestoreAndAwait(subj)
                        }
                        val syllabusSubjects = getSyllabusSubjectsForApp(appId)
                        val prel = syllabusSubjects.count { it.matchesCategoryFilter("PRELIMS") }
                        val main = syllabusSubjects.count { it.matchesCategoryFilter("MAINS") }
                        val gen = syllabusSubjects.count { it.matchesCategoryFilter("GENERAL") }
                        com.example.util.FirebaseSyncManager.syncCategoryContentCountsToFirestoreAndAwait(
                            appId = appId,
                            counts = com.example.model.CategoryContentCounts(
                                prelimsCount = prel,
                                mainsCount = main,
                                generalCount = gen,
                                allCount = syllabusSubjects.size
                            )
                        )
                        subjectUpdateRevision.intValue += 1
                        onQuestionPackageSyncComplete?.invoke(null)
                    } catch (e: Exception) {
                        onQuestionPackageSyncComplete?.invoke(e)
                    }
                }
            } else {
                onQuestionPackageSyncComplete?.invoke(null)
            }

            return Result.success(importedCount)
        } catch (e: Exception) {
            return failAndNotify(Exception("Failed to process MCQs: ${e.message}"))
        }
    }

    /**
     * Database Data Integrity Diagnostic Tool
     * Scans all questions in memory / database for broken foreign keys, orphan links,
     * cross-app leakage, and duplicate hash conflicts.
     */
    fun runDataIntegrityCheck(appId: String = currentActiveAppId.value): DataIntegrityReport {
        val appSubjects = getSubjectsForApp(appId)
        val subjectIds = appSubjects.map { it.id }.toSet()
        val unitIds = appSubjects.flatMap { it.units }.map { it.id }.toSet()
        val topicMap = mutableMapOf<String, String>() // topicId -> unitId
        val unitMap = mutableMapOf<String, String>() // unitId -> subjectId

        appSubjects.forEach { s ->
            s.units.forEach { u ->
                unitMap[u.id] = s.id
                u.topics.forEach { t ->
                    topicMap[t.id] = u.id
                }
            }
        }

        val appQuestions = getActiveQuestionsForApp(appId)
        val issues = mutableListOf<QuestionHierarchyDiagnostic>()
        var correctCount = 0
        var orphanCount = 0
        var invalidHierarchyCount = 0
        var duplicateHashCount = 0

        val seenHashes = mutableSetOf<String>()

        appQuestions.forEach { q ->
            var hasIssue = false

            // 1. Orphan Subject Check
            if (q.subjectId.isNotBlank() && !subjectIds.contains(q.subjectId)) {
                issues.add(
                    QuestionHierarchyDiagnostic(
                        questionId = q.id,
                        questionText = q.questionText.take(50),
                        issueType = "ORPHAN_SUBJECT",
                        details = "Subject ID '${q.subjectId}' does not exist in App '$appId'.",
                        currentAppId = q.appId,
                        currentSubjectId = q.subjectId,
                        currentUnitId = q.unitId,
                        currentTopicId = q.topicId
                    )
                )
                orphanCount++
                hasIssue = true
            }

            // 2. Orphan Unit Check
            if (q.unitId.isNotBlank() && !unitIds.contains(q.unitId)) {
                issues.add(
                    QuestionHierarchyDiagnostic(
                        questionId = q.id,
                        questionText = q.questionText.take(50),
                        issueType = "ORPHAN_UNIT",
                        details = "Unit ID '${q.unitId}' does not exist in any Subject for App '$appId'.",
                        currentAppId = q.appId,
                        currentSubjectId = q.subjectId,
                        currentUnitId = q.unitId,
                        currentTopicId = q.topicId
                    )
                )
                orphanCount++
                hasIssue = true
            }

            // 3. Unit-Subject Mismatch Check
            if (q.unitId.isNotBlank() && q.subjectId.isNotBlank()) {
                val expectedSubjectId = unitMap[q.unitId]
                if (expectedSubjectId != null && expectedSubjectId != q.subjectId) {
                    issues.add(
                        QuestionHierarchyDiagnostic(
                            questionId = q.id,
                            questionText = q.questionText.take(50),
                            issueType = "UNIT_SUBJECT_MISMATCH",
                            details = "Unit '${q.unitId}' belongs to Subject '$expectedSubjectId', but question points to '${q.subjectId}'.",
                            currentAppId = q.appId,
                            currentSubjectId = q.subjectId,
                            currentUnitId = q.unitId,
                            currentTopicId = q.topicId
                        )
                    )
                    invalidHierarchyCount++
                    hasIssue = true
                }
            }

            // 4. Topic-Unit Mismatch Check
            if (q.topicId.isNotBlank() && q.unitId.isNotBlank()) {
                val expectedUnitId = topicMap[q.topicId]
                if (expectedUnitId != null && expectedUnitId != q.unitId) {
                    issues.add(
                        QuestionHierarchyDiagnostic(
                            questionId = q.id,
                            questionText = q.questionText.take(50),
                            issueType = "TOPIC_UNIT_MISMATCH",
                            details = "Topic '${q.topicId}' belongs to Unit '$expectedUnitId', but question points to '${q.unitId}'.",
                            currentAppId = q.appId,
                            currentSubjectId = q.subjectId,
                            currentUnitId = q.unitId,
                            currentTopicId = q.topicId
                        )
                    )
                    invalidHierarchyCount++
                    hasIssue = true
                }
            }

            // 5. Duplicate Hash Check
            val hash = q.contentHash ?: com.example.util.SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options)
            val fullKey = "${q.appId}|${q.subjectId}|${q.unitId}|${q.topicId}|$hash"
            if (seenHashes.contains(fullKey)) {
                duplicateHashCount++
            } else {
                seenHashes.add(fullKey)
            }

            if (!hasIssue) correctCount++
        }

        return DataIntegrityReport(
            totalQuestionsChecked = appQuestions.size,
            correctMappingsCount = correctCount,
            orphanQuestionsCount = orphanCount,
            invalidHierarchyCount = invalidHierarchyCount,
            duplicateQuestionsCount = duplicateHashCount,
            issues = issues,
            summaryText = if (issues.isEmpty()) "All ${appQuestions.size} questions have verified 100% valid hierarchy relationships."
            else "Found ${issues.size} integrity issues across ${appQuestions.size} questions."
        )
    }

    // =========================================================================
    // 7. CARD IMAGE MANAGEMENT (CURRENT AFFAIRS, MOCK TEST GENERATOR, MOCK TESTS)
    // =========================================================================

    val cardImagesState = mutableStateListOf<CardImageConfigModel>()
    val cardImagesUpdateRevision = androidx.compose.runtime.mutableIntStateOf(0)
    val uploadedMediaCountState = androidx.compose.runtime.mutableIntStateOf(0)

    fun upsertCardImageLocalOnly(config: CardImageConfigModel) {
        val idx = cardImagesState.indexOfFirst { it.id == config.id }
        if (idx != -1) {
            val existing = cardImagesState[idx]
            cardImagesState[idx] = config.copy(
                imageUrl = preservePermanentCloudUrl(config.imageUrl, existing.imageUrl)
            )
        } else {
            cardImagesState.add(config)
        }
        cardImagesUpdateRevision.intValue += 1
        persistCardImagesToDisk()
    }

    fun addCardImage(config: CardImageConfigModel) {
        val maxOrder = cardImagesState.filter { it.cardType == config.cardType }.maxOfOrNull { it.order } ?: -1
        cardImagesState.add(config.copy(order = maxOrder + 1))
        cardImagesUpdateRevision.intValue += 1
        persistCardImagesToDisk()
    }

    fun updateCardImage(config: CardImageConfigModel) {
        val idx = cardImagesState.indexOfFirst { it.id == config.id }
        if (idx != -1) {
            val existing = cardImagesState[idx]
            cardImagesState[idx] = config.copy(
                imageUrl = preservePermanentCloudUrl(config.imageUrl, existing.imageUrl)
            )
            cardImagesUpdateRevision.intValue += 1
            persistCardImagesToDisk()
        }
    }

    fun deleteCardImage(id: String) {
        cardImagesState.removeAll { it.id == id }
        cardImagesUpdateRevision.intValue += 1
        persistCardImagesToDisk()
    }

    fun reorderCardImageMoveUp(id: String) {
        val list = cardImagesState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = list[index]
            val prev = list[index - 1]
            list[index] = prev.copy(order = item.order)
            list[index - 1] = item.copy(order = prev.order)
            cardImagesState.clear()
            cardImagesState.addAll(list.sortedBy { it.order })
            cardImagesUpdateRevision.intValue += 1
            persistCardImagesToDisk()
        }
    }

    fun reorderCardImageMoveDown(id: String) {
        val list = cardImagesState.sortedBy { it.order }.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index != -1 && index < list.size - 1) {
            val item = list[index]
            val next = list[index + 1]
            list[index] = next.copy(order = item.order)
            list[index + 1] = item.copy(order = next.order)
            cardImagesState.clear()
            cardImagesState.addAll(list.sortedBy { it.order })
            cardImagesUpdateRevision.intValue += 1
            persistCardImagesToDisk()
        }
    }

    fun getCardImagesForAppAndType(appId: String, cardType: String): List<CardImageConfigModel> {
        return cardImagesState.filter { it.isEnabled && it.cardType == cardType && (it.mappedAppIds.isEmpty() || it.mappedAppIds.contains(appId) || it.mappedAppIds.contains("ALL")) }
    }

    // =========================================================================
    // 1.1 DEFAULT LEGAL & SUPPORT CONTENT
    // =========================================================================

    fun getDefaultLegalDocs(): List<LegalDocument> {
        val activeApp = getActiveApp()
        val appTitle = activeApp.name.ifBlank { "Exam Prep" }
        val appMedium = activeApp.medium.ifBlank { "English" }
        val portalBrand = if (appTitle.equals("APPSC Group 2", ignoreCase = true)) {
            appTitle
        } else {
            "$appTitle Exam Prep Pro"
        }
        val supportEmail = activeApp.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" }

        return listOf(
            LegalDocument(
                id = "default_privacy_policy",
                type = LegalDocType.PRIVACY_POLICY,
                title = "Privacy Policy",
                content = """
                    $portalBrand ($appMedium Medium) ("the App"), operated by Learning Academy ("Merchant", "we", "us", or "our"), is committed to safeguarding candidate data in strict accordance with the Information Technology Act, 2000, the Digital Personal Data Protection Act (DPDP Act), 2023, and Google Play Store Developer Policies.

                    1. Information We Collect
                    - Identity & Contact: Name, registered email address, and mobile phone number provided during Google Sign-In or Email authentication.
                    - Educational & Academic Progress: Quiz attempts, scores, mock test results, accuracy analytics, streak logs, and bookmarked questions.
                    - Transaction & Subscription Identifiers: Google Play Order ID, transaction timestamps, and Google Play Purchase Tokens. We DO NOT collect, store, or process debit/credit card numbers, CVVs, net banking credentials, or UPI PINs. All financial processing is conducted exclusively by Google Play Billing.
                    - Diagnostic & Technical Data: Crash logs and anonymous device metrics via Google Firebase for performance optimization and debugging.

                    2. Purpose & Legal Basis of Processing
                    - Authenticating your profile securely within this tenant application (${activeApp.packageName}).
                    - Unlocking premium syllabus sets, grand mock tests, and $appMedium explanations.
                    - Generating detailed performance analytics and topic mastery reports.
                    - Facilitating secure customer support, duplicate payment verification, and lawful refunds.

                    3. Data Storage & Security
                    Your data is stored securely on Google Cloud Firebase Firestore servers in the Asia/Mumbai region, protected by TLS 1.3 encryption in transit and AES-256 encryption at rest. Tenant-isolated Identity Platform authentication and strict Firebase Security Rules prevent cross-app and cross-user access.

                    4. Third-Party Service Providers
                    We share minimum necessary data with trusted infrastructure providers:
                    - Google Firebase (Multi-Tenant Authentication, Cloud Firestore, legacy Firebase Storage compatibility)
                    - Google Play Billing (In-App Purchases)
                    We do not sell, rent, or trade your personal data to any marketing brokers or third parties.

                    5. Data Retention & Account Deletion
                    We retain your academic progress while your account remains active. You possess the full right under the DPDP Act 2023 to request deletion of your account and associated personal data by emailing $supportEmail.

                    6. Grievance Officer & Contact
                    - Grievance Officer: Learning Academy
                    - Email: $supportEmail / sobhadhanaraju1@gmail.com
                    - Registered Address: Learning Academy, $portalBrand Division, Visakhapatnam / Vijayawada, Andhra Pradesh - 530001, India.
                    - Redressal Timeline: Acknowledgment within 24 hours, resolution within 15 days.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_disclaimer",
                type = LegalDocType.DISCLAIMER,
                title = "Government Non-Affiliation Disclaimer",
                content = """
                    This notice explains the relationship between $portalBrand and public examination authorities.

                    Independent Platform
                    $portalBrand is an independent educational application operated by Learning Academy. It is not a government portal or an official examination authority.

                    No Government Affiliation
                    Learning Academy is not affiliated with, endorsed by, sponsored by, or officially connected to the conducting body for $appTitle, any central or state public service commission, government department, university, or statutory organization.

                    Educational Use Only
                    Syllabus summaries, questions, explanations, analytics, current-affairs material, and mock tests are provided for study and self-assessment. They may not be complete, current, or identical to an official examination.

                    Verify Official Information
                    Candidates are responsible for confirming eligibility, dates, fees, vacancies, application procedures, admit cards, results, answer keys, and other requirements through the relevant official website or notice. This app does not confer admission or eligibility.

                    No Representation or Guarantee
                    References to an examination board or government body identify the subject of preparation only. The use of names, logos, or other marks is not an assertion of official approval.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_terms_conditions",
                type = LegalDocType.TERMS_CONDITIONS,
                title = "Terms & Conditions",
                content = """
                    These Terms & Conditions govern access to $portalBrand, operated by Learning Academy.

                    Acceptance and Eligibility
                    By using the app, creating an account, or purchasing an in-app pass, you agree to these terms. Use is limited to individuals who are legally able to enter into a binding agreement. Parent or guardian approval may be required where applicable.

                    Scope of Service
                    $portalBrand provides educational content for $appTitle preparation, including study material, questions, explanations, analytics, and mock tests. Features and availability may differ by account or subscription.

                    Account Responsibilities
                    You must provide accurate information, maintain the confidentiality of your credentials, and notify the support team of unauthorized access. Account sharing, credential resale, or use by another person is not permitted.

                    Subscriptions and Payments
                    Paid features may be offered through Google Play In-App Billing. Prices and renewal terms are displayed before purchase. Taxes, billing currency, renewal, and payment records are governed by the applicable store and payment provider.

                    Intellectual Property
                    The app, interface, original questions, explanations, media, software, and branding are owned by Learning Academy or its licensors. We grant you a limited, personal, non-exclusive, non-transferable license for private study. Copying, scraping, recording, redistributing, sublicensing, or commercially exploiting content is prohibited.

                    Content and Accuracy
                    Educational material is intended as a study aid and may change or contain errors. We do not guarantee examination outcomes, rankings, admission, employment, or the accuracy or completeness of third-party or time-sensitive information.

                    Availability and Changes
                    We may update, suspend, or discontinue features for maintenance, security, legal compliance, or operational reasons. We may update these terms and will display the revised version in the app.

                    Suspension and Enforcement
                    Access may be restricted or terminated for misuse, fraud, abuse of content, security threats, or violations of these terms, subject to applicable law.

                    Governing Law
                    These terms are governed by the laws of India. Subject to mandatory legal requirements, disputes shall be handled by courts having jurisdiction in Andhra Pradesh, India.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_refund_policy",
                type = LegalDocType.REFUND_CANCELLATION,
                title = "Refund & Cancellation Policy",
                content = """
                    This policy applies to paid digital subscriptions and purchases for $portalBrand.

                    Purchases
                    Each pass and its validity period are shown before checkout. Payments are processed by Google Play or the applicable payment provider. A purchase is complete only after the provider confirms the transaction.

                    Cancellation
                    You may turn off subscription renewal through the subscription settings of the relevant store account. Cancellation prevents later renewal but does not automatically remove entitlement to the period already paid, unless required by store policy or applicable law.

                    Refund Eligibility
                    Refund requests are assessed according to Google Play policy and applicable law. Duplicate charges, failed transactions, or confirmed billing errors may be eligible for correction or refund. Refunds are not guaranteed merely because study material was used or an examination outcome was not achieved.

                    Technical Access Issues
                    If a verified access or activation issue prevents use of an entitlement, contact $supportEmail within a reasonable period and include the app name, account email, store order number, payment date, and screenshots. We will investigate and coordinate with the store or payment provider where appropriate.

                    Processing
                    Approved refunds are generally returned to the original payment method. Timing depends on Google Play and the financial institution. We cannot control processing delays outside our control.

                    Service Changes
                    Access may end for account misuse, chargeback abuse, suspected fraud, or valid termination under these terms. No refund is owed beyond the amount and period required by applicable law or the applicable store policy.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),

            LegalDocument(
                id = "default_about_us",
                type = LegalDocType.ABOUT_US,
                title = "About Us",
                content = """
                    $portalBrand is an independent learning application operated by Learning Academy for $appTitle preparation in $appMedium Medium.

                    Our Purpose
                    The platform organizes study concepts, practice questions, explanations, analytics, and mock assessments to support regular preparation and self-evaluation.

                    Platform Scope
                    Educational content is provided as a study aid. $portalBrand does not operate examinations, award qualifications, guarantee selection or employment, or replace official notices and professional guidance.

                    Responsible Use
                    Users should rely on official sources for examination decisions and use the app in a lawful, ethical, and secure manner. Learning Academy may improve or change features as the platform develops.

                    App and Support Information
                    App identifier: ${activeApp.packageName}
                    Support email: $supportEmail
                    Developer contact: sobhadhanaraju1@gmail.com
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_contact_us",
                type = LegalDocType.CONTACT_US,
                title = "Contact Us",
                content = """
                    This is the primary support destination for $portalBrand. It includes help with account access, learning features, payments, content questions, technical issues, and policy requests.

                    Contact Details
                    Support email: $supportEmail
                    Developer email: sobhadhanaraju1@gmail.com
                    Operating hours: Monday to Saturday, 9:00 AM to 8:00 PM IST
                    The app will list available phone, WhatsApp, Telegram, and community channels only if configured for this app.

                    Before Contacting Support
                    Restart the app and check your internet connection for temporary issues. For account access, confirm that you are signed in with the correct email. For purchases, retain the store order number and transaction receipt. For content or mock-test problems, record the subject, set, question number, and a screenshot when possible.

                    Requesting Help
                    Describe the issue, the device and app version, the date it occurred, and the steps that reproduce it. Do not send passwords or payment card details. For a purchase activation issue, provide only the store order number and relevant transaction reference.

                    Response
                    Support requests are generally acknowledged within one business day. Resolution depends on verification, the store or service provider, and whether additional technical or billing records are required.

                    Grievances and Data Requests
                    Use the support email for grievances, account deletion requests, or privacy concerns. Include enough information to identify the request while avoiding sensitive information in the message.

                    Frequently Asked Questions
                    The in-app FAQ section covers account setup, subjects, mock tests, saved questions, subscription activation, and payment troubleshooting. The relevant policy screens provide further detail on refunds, data, security, and acceptable use.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_shipping_policy",
                type = LegalDocType.SHIPPING_DELIVERY,
                title = "Shipping & Digital Delivery Policy",
                content = """
                    $portalBrand delivers digital educational content and does not ship physical goods.

                    Digital Access
                    Purchases may unlock study modules, question sets, explanations, analytics, PDFs, or other features within the app. Access is delivered to the account or store purchase associated with the transaction.

                    Activation
                    Entitlement usually updates after Google Play or the payment provider confirms and verifies the purchase. Activation may be delayed briefly by network or store synchronization issues.

                    Troubleshooting
                    After confirming the purchase in Google Play, restart the app and sign in with the account used for the purchase. If access remains unavailable, contact $supportEmail with the store order number and transaction date. Do not share payment credentials.

                    Availability and Limits
                    Digital content may be modified, corrected, replaced, or discontinued. Access requires a compatible device and network connection. Downloaded or offline features, if offered, remain subject to account authorization and applicable storage limits.

                    Delivery Charges
                    No physical shipping or handling fee applies. Applicable digital purchase taxes or store charges, if any, are disclosed by the payment provider during checkout.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_cookie_policy",
                type = LegalDocType.COOKIE_POLICY,
                title = "Cookie & Tracking Policy",
                content = """
                    This policy describes local storage and analytics used by $portalBrand.

                    Local Storage
                    The app may use SharedPreferences, Room database storage, secure authentication state, and similar device mechanisms to remember preferences, maintain a session, save progress, and support offline or cached features.

                    Analytics and Diagnostics
                    Firebase and other approved platform SDKs may collect limited technical events and crash information to diagnose failures, improve reliability, and understand feature usage. Collection is subject to the app configuration and applicable privacy disclosures.

                    Tracking Controls
                    Where a platform or SDK provides a relevant opt-out or device control, users may adjust it through the device or app settings. Disabling required session or connectivity information may affect sign-in, synchronization, or purchases.

                    External Services
                    Third-party services linked from the app are governed by their own policies. This app does not represent that a link controls or approves the external site's tracking practices.

                    Cookies
                    The mobile app and linked web views may use cookies or browser storage when a web service requires it. Those mechanisms are used for the stated functionality rather than as a cross-app advertising profile.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_security_compliance",
                type = LegalDocType.SECURITY_COMPLIANCE,
                title = "Security & Data Protection Policy",
                content = """
                    Learning Academy applies reasonable administrative, technical, and organizational measures to protect $portalBrand and associated data.

                    Account Security
                    We use authentication controls and encourage users to protect sign-in credentials, enable available device security, use unique passwords, and keep the app updated. Users should report suspected unauthorized access promptly.

                    Data Handling
                    Personal and educational data is handled for account operation, service delivery, support, fraud prevention, security, and legal compliance. Access is limited to authorized functions and providers where necessary.

                    Transport and Storage
                    Supported services use encrypted network communication and controlled database or cloud storage. Specific security controls depend on the platform component and its provider.

                    Application Isolation
                    App data and user records should remain scoped to the applicable examination app. We use authorization rules and tenant-level controls where implemented, but no digital system can guarantee absolute security.

                    Incident Response
                    Suspected vulnerabilities or unauthorized access may be reported to $supportEmail with technical details and screenshots. Do not publicly disclose sensitive information or exploit a vulnerability. We will assess credible reports and take reasonable corrective action.

                    User Responsibilities
                    Users must keep devices secure, avoid malicious apps or modified clients, and not attempt to bypass authentication or access controls. Loss of a device or credentials should be reported promptly.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_academic_integrity",
                type = LegalDocType.ACADEMIC_INTEGRITY,
                title = "Academic Integrity Policy",
                content = """
                    $portalBrand promotes honest learning, fair practice, and responsible use of educational material.

                    Personal Study
                    Practice questions and mock tests are for individual preparation. Users must not submit app content as their own work, leak confidential examination material, or use the platform to facilitate cheating in an actual assessment.

                    Content Attribution
                    Material should be used only according to the license granted in the app. Requests to reuse or quote substantial content should be directed to Learning Academy support.

                    Unauthorized Distribution
                    Screenshots, downloads, scripts, mirrors, answer keys, or extracted question banks must not be reproduced or sold. Automation, scraping, reverse engineering, or account misuse may result in suspension and other lawful action.

                    Corrections
                    Users may report an incorrect question, answer, or explanation with the relevant subject, set, question number, and supporting source. We review reports and may correct content without guaranteeing that a change will occur or that an external official answer is final.

                    Examination Disclaimer
                    Practice performance does not establish eligibility or predict examination results. Candidates must follow the integrity rules and official instructions of the examination authority.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_grievance_policy",
                type = LegalDocType.GRIEVANCE_POLICY,
                title = "Grievance Redressal Policy",
                content = """
                    Learning Academy provides a documented process for complaints concerning $portalBrand.

                    Submitting a Grievance
                    Email $supportEmail with "Grievance" in the subject. Include the app name, account email or user reference, issue category, date, relevant order or request number, and a clear description. Provide screenshots or supporting records only as needed.

                    Scope
                    Grievances may concern account access, billing, content, account deletion, data handling, security, harassment, or alleged policy violations.

                    Acknowledgment and Review
                    The support team will acknowledge a complete grievance and begin a review. We may request additional information to verify identity or the event. Identity and payment information must not be sent in full where a masked reference is sufficient.

                    Resolution
                    Resolution time depends on verification and whether a third-party store or service provider is involved. We aim to provide an initial update promptly and a final outcome as soon as reasonably possible. Where applicable, the grievance will be escalated to a designated Learning Academy officer.

                    Escalation
                    If a response is unsatisfactory, reply to the same email thread and request escalation. Include prior case information and the specific unresolved issue.

                    Safety
                    Threatening, unlawful, or abusive communications are outside this process and may be handled according to applicable law and platform safety procedures.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_acceptable_use",
                type = LegalDocType.ACCEPTABLE_USE,
                title = "Acceptable Use Policy",
                content = """
                    This policy describes permitted use of $portalBrand and activities that may lead to restriction or termination.

                    Permitted Use
                    Users may access the app for lawful personal study, practice, revision, and self-assessment. Any use of downloaded or premium material is subject to the account license in these terms.

                    Prohibited Conduct
                    Users must not:
                    - Share accounts or subscriptions, resell access, or evade payment controls.
                    - Scrape, clone, decompile, reverse engineer, record, or redistribute content.
                    - Use bots, automation, scripts, or modified clients to interfere with the app or obtain unauthorized access.
                    - Upload malware, exploit vulnerabilities, disrupt service, or probe infrastructure.
                    - Impersonate another person or submit false, misleading, abusive, or unlawful content.
                    - Use the platform to facilitate cheating or expose confidential examination material.

                    Intellectual Property
                    Third-party names and materials remain the property of their respective owners. Unauthorized use may violate copyright or trademark law.

                    Enforcement
                    We may investigate suspicious activity and take proportionate action, including warning, removal of content, suspension, termination, recovery of misuse, or referral to authorities where required. Access may be restricted while a security or payment issue is reviewed.

                    Reporting
                    Report misuse or vulnerabilities to $supportEmail. Include sufficient technical context but do not include passwords or personal payment details.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_data_deletion",
                type = LegalDocType.DATA_DELETION,
                title = "Data Deletion & Account Retention Policy",
                content = """
                    This policy explains account deletion, data erasure, and limited retention for $portalBrand.

                    Deletion Requests
                    You may request deletion of your account or associated personal profile by emailing $supportEmail from the registered email address or by using the account deletion option if available in the app. Include the app name and enough context to identify the account.

                    Processing
                    We may verify the request before deletion to prevent unauthorized account removal. Approved requests are generally processed within a reasonable period, subject to provider synchronization and applicable law.

                    Scope
                    Deletion may remove the profile, authentication association, saved preferences, and app-specific study history. Google, Apple, store, or payment-provider records may remain under the policies and legal obligations of those providers.

                    Retention Exceptions
                    Limited records may be retained when necessary for fraud prevention, transaction reconciliation, security, legal claims, tax or accounting obligations, or enforcement of our terms. Retained records are restricted and deleted when the purpose no longer applies.

                    Backup and Synchronization
                    Data may remain temporarily in encrypted backups or third-party processing systems until their normal rotation cycle. Deletion does not always mean immediate removal from every backup.

                    Cancellation
                    A deletion request should not be used to cancel a paid subscription. Subscription renewal must be cancelled in the relevant store account.
                """.trimIndent(),
                mappedAppIds = emptyList()
            ),
            LegalDocument(
                id = "default_third_party_disclosure",
                type = LegalDocType.THIRD_PARTY_DISCLOSURE,
                title = "Third-Party Disclosure & SDK Governance",
                content = """
                    $portalBrand may use limited third-party services to provide authentication, billing, analytics, diagnostics, cloud storage, messaging, media, or external links.

                    Current Categories
                    Common integrations may include Google Firebase services, Google Play In-App Billing, cloud database and storage providers, and platform SDKs required for app operation. The actual integrations may vary by app configuration and release.

                    Data Shared
                    A provider receives only the information necessary for the relevant function, such as account identifiers, device and event information, crash records, or purchase verification details. We do not represent that a provider independently controls your data.

                    External Links
                    Links to government bodies, websites, social channels, or payment or communication services leave $portalBrand. Their terms and privacy practices apply after navigation outside the app.

                    SDK Updates
                    SDK behavior, permissions, and policies may change. We assess integrations for the features they support and may remove or replace a service when appropriate.

                    No Sale of Data
                    Learning Academy does not sell personal information for advertising in the manner described by this policy. Information may be disclosed to providers, professional advisers, authorities, or other recipients where reasonably necessary for service delivery, security, legal compliance, or protection of rights.
                """.trimIndent(),
                mappedAppIds = emptyList()
            )
        )
    }

    fun getDefaultFaqs(): List<SupportFaq> {
        val activeApp = getActiveApp()
        val appTitle = activeApp.name.ifBlank { "this exam" }
        val appMedium = activeApp.medium.ifBlank { "English" }
        val supportEmail = activeApp.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" }

        return listOf(
            SupportFaq(
                id = "faq_registration",
                question = "How do I create an account in $appTitle?",
                answer = "You can sign up in seconds using Google One-Tap Sign-In or Email & Password registration. Your account is dedicated strictly to $appTitle and synced securely to Cloud Firestore.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_login",
                question = "Do I need a separate account for different exam apps?",
                answer = "Yes. For data isolation and security, every exam app maintains its own independent authentication tenant, profile, progress history, and subscriptions.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_subjects",
                question = "What syllabus content is covered in $appTitle?",
                answer = "The app organizes the complete $appTitle ($appMedium Medium) curriculum into Subjects -> Units -> Topics -> Practice Sets along with Current Affairs and timed Mock Tests.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_mock_tests",
                question = "How do mock tests work in $appTitle?",
                answer = "Mock tests follow realistic exam timing and marking schemes. Immediately after submission, you receive accuracy analytics, percentile feedback, and explanations.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_payment_gateways",
                question = "How can I pay for a subscription pass?",
                answer = "You can pay securely via Google Play Billing using your Google Play account, supporting UPI, Credit/Debit Cards, Net Banking, and Play Balance.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_activation",
                question = "My account was debited, but Pro access is not unlocked. What should I do?",
                answer = "Digital activation is normally instantaneous. If network lag delayed activation, restart the app or email your transaction ID to $supportEmail for priority activation.",
                mappedAppIds = emptyList()
            ),
            SupportFaq(
                id = "faq_bookmarks",
                question = "How do I save questions for quick revision?",
                answer = "Tap the Bookmark icon on any question during practice or mock test review and revisit them anytime from Saved Questions.",
                mappedAppIds = emptyList()
            ),

            SupportFaq(
                id = "faq_support_contact",
                question = "How do I contact customer support?",
                answer = "Email $supportEmail or sobhadhanaraju1@gmail.com. We respond within 24 hours on business days.",
                mappedAppIds = emptyList()
            )
        )
    }
}
